/**
 * Copyright (C) Marten Prieß (original work)
 * Copyright (C) 2026 Favrit AS (modifications)
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * http://www.apache.org/licenses/LICENSE-2.0
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.favrit.dbschedulerlog.jdbc;

import com.github.kagkarlsson.scheduler.jdbc.AutodetectJdbcCustomization;
import com.github.kagkarlsson.scheduler.jdbc.JdbcCustomization;
import com.github.kagkarlsson.scheduler.serializer.Serializer;
import com.favrit.dbschedulerlog.ExecutionLog;
import com.favrit.dbschedulerlog.LogRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.io.NotSerializableException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Duration;

public class JdbcLogRepository implements LogRepository {

    public static final String DEFAULT_TABLE_NAME = "scheduled_execution_logs";

    private static final Logger LOG = LoggerFactory.getLogger(JdbcLogRepository.class);
    private final DataSource dataSource;
    private final Serializer serializer;
    private final JdbcCustomization jdbcCustomization;
    // Package-private so JdbcLogRepositoryTest can assert the custom table name
    // flows through into the prepared SQL without needing an embedded database.
    final String insertSql;

    // Two Timers sharing the same name, distinguished by the outcome tag —
    // gives us both a rate/count and a duration histogram per outcome.
    private final Timer writesSuccess;
    private final Timer writesFailure;
    private final Counter serializeNotSerializable;
    private final Counter serializeOther;


    public JdbcLogRepository(DataSource dataSource, Serializer serializer, String tableName, MeterRegistry meterRegistry) {
        this(tableName, dataSource, serializer, new AutodetectJdbcCustomization(dataSource), meterRegistry);
    }

    public JdbcLogRepository(String tableName, DataSource dataSource, Serializer serializer,
                             JdbcCustomization jdbcCustomization, MeterRegistry meterRegistry) {
        this.dataSource = dataSource;
        this.serializer = serializer;
        this.jdbcCustomization = jdbcCustomization;
        this.insertSql = """
            insert into %s (
              task_name, task_instance, task_data, picked_by,
              time_started, time_finished, succeeded, duration_ms,
              exception_class, exception_message, exception_stacktrace
            ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.formatted(tableName);
        this.writesSuccess = Timer.builder("db.scheduler.log.writes")
            .description("Time spent inserting execution log rows")
            .tag("outcome", "success")
            .register(meterRegistry);
        this.writesFailure = Timer.builder("db.scheduler.log.writes")
            .description("Time spent inserting execution log rows")
            .tag("outcome", "failure")
            .register(meterRegistry);
        this.serializeNotSerializable = Counter.builder("db.scheduler.log.serialize.failures")
            .description("task_data serialization failures — payload dropped, log row still written with null task_data")
            .tag("reason", "not_serializable")
            .register(meterRegistry);
        this.serializeOther = Counter.builder("db.scheduler.log.serialize.failures")
            .description("task_data serialization failures — payload dropped, log row still written with null task_data")
            .tag("reason", "other")
            .register(meterRegistry);
    }

    @Override
    public void insert(ExecutionLog log) {
        long startNanos = System.nanoTime();
        try (Connection c = dataSource.getConnection();
             PreparedStatement p = c.prepareStatement(insertSql)) {
            Throwable cause = log.cause();
            p.setString(1, log.taskInstance().getTaskName());
            p.setString(2, log.taskInstance().getId());
            p.setBytes(3, serialize(log.taskInstance().getData()));
            p.setString(4, log.pickedBy());
            jdbcCustomization.setInstant(p, 5, log.timeStarted());
            jdbcCustomization.setInstant(p, 6, log.timeFinished());
            p.setBoolean(7, log.succeeded());
            p.setLong(8, Duration.between(log.timeStarted(), log.timeFinished()).toMillis());
            p.setString(9, cause != null ? cause.getClass().getName() : null);
            p.setString(10, cause != null ? cause.getMessage() : null);
            p.setString(11, getStacktrace(cause));
            p.executeUpdate();
            // Explicit commit when the pool hands us a non-auto-commit connection
            // (e.g. NoAutoCommitPostgresqlCompatibilityTest). Under normal Hikari
            // defaults (autoCommit=true) this is a no-op path.
            if (!c.getAutoCommit()) {
                c.commit();
            }
            writesSuccess.record(Duration.ofNanos(System.nanoTime() - startNanos));
        } catch (SQLException e) {
            writesFailure.record(Duration.ofNanos(System.nanoTime() - startNanos));
            LOG.error("Failed to insert execution-log for task={} instance={}",
                log.taskInstance().getTaskName(), log.taskInstance().getId(), e);
        }
    }

    private String getStacktrace(Throwable cause) {
        if (cause == null) {
            return null;
        }
        StringWriter writer = new StringWriter();
        cause.printStackTrace(new PrintWriter(writer));
        return writer.toString();
    }

    private byte[] serialize(Object value) {
        if (serializer == null || value == null) {
            return null;
        }
        try {
            return serializer.serialize(value);
        } catch (Exception e) {
            if (e.getCause() instanceof NotSerializableException) {
                serializeNotSerializable.increment();
                LOG.warn("task data of type {} is not serializable — implement java.io.Serializable", value.getClass().getName());
            } else {
                serializeOther.increment();
                LOG.error("serialization failed for {}", value.getClass(), e);
            }
            return null;
        }
    }

}
