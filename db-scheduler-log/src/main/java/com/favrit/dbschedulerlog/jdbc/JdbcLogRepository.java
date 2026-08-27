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

import com.github.kagkarlsson.jdbc.JdbcRunner;
import com.github.kagkarlsson.jdbc.SQLRuntimeException;
import com.github.kagkarlsson.scheduler.jdbc.AutodetectJdbcCustomization;
import com.github.kagkarlsson.scheduler.jdbc.JdbcCustomization;
import com.github.kagkarlsson.scheduler.serializer.Serializer;
import com.favrit.dbschedulerlog.ExecutionLog;
import com.favrit.dbschedulerlog.LogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.io.NotSerializableException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.sql.PreparedStatement;
import java.time.Duration;

public class JdbcLogRepository implements LogRepository {

    public static final String DEFAULT_TABLE_NAME = "scheduled_execution_logs";

    private static final Logger LOG = LoggerFactory.getLogger(JdbcLogRepository.class);
    private final JdbcRunner jdbcRunner;
    private final Serializer serializer;
    private final JdbcCustomization jdbcCustomization;
    private final IdProvider idProvider;
    // Package-private so JdbcLogRepositoryTest can assert the custom table name
    // flows through into the prepared SQL without needing an embedded database.
    final String insertSql;


    public JdbcLogRepository(DataSource dataSource, Serializer serializer, String tableName, IdProvider idProvider) {
        this(tableName, new JdbcRunner(dataSource, true), serializer, new AutodetectJdbcCustomization(dataSource), idProvider);
    }

    public JdbcLogRepository(String tableName, JdbcRunner jdbcRunner, Serializer serializer, JdbcCustomization jdbcCustomization, IdProvider idProvider) {
        this.jdbcRunner = jdbcRunner;
        this.serializer = serializer;
        this.jdbcCustomization = jdbcCustomization;
        this.idProvider = idProvider;
        // ON CONFLICT DO NOTHING: silently skip duplicate ids instead of raising
        // a constraint-violation exception. Postgres-only syntax — this fork
        // already dropped support for other databases.
        this.insertSql = """
            insert into %s (
              id, task_name, task_instance, task_data, picked_by,
              time_started, time_finished, succeeded, duration_ms,
              exception_class, exception_message, exception_stacktrace
            ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            on conflict (id) do nothing
            """.formatted(tableName);
    }

    @Override
    public boolean createIfNotExists(ExecutionLog log) {
        try {
            int rowsAffected = jdbcRunner.execute(
                insertSql,
                (PreparedStatement p) -> {
                    Throwable cause = log.cause();
                    p.setLong(1, idProvider.nextId());
                    p.setString(2, log.taskInstance().getTaskName());
                    p.setString(3, log.taskInstance().getId());
                    p.setBytes(4, serialize(log.taskInstance().getData()));
                    p.setString(5, log.pickedBy());
                    jdbcCustomization.setInstant(p, 6, log.timeStarted());
                    jdbcCustomization.setInstant(p, 7, log.timeFinished());
                    p.setBoolean(8, log.succeeded());
                    p.setLong(9, Duration.between(log.timeStarted(), log.timeFinished()).toMillis());
                    p.setString(10, cause != null ? cause.getClass().getName() : null);
                    p.setString(11, cause != null ? cause.getMessage() : null);
                    p.setString(12, getStacktrace(cause));
                });
            // 0 rows means ON CONFLICT DO NOTHING skipped a duplicate id.
            return rowsAffected > 0;
        } catch (SQLRuntimeException e) {
            LOG.error("Failed to insert execution-log for task={} instance={}",
                log.taskInstance().getTaskName(), log.taskInstance().getId(), e);
            return false;
        }
    }

    protected String getStacktrace(Throwable cause) {
        if (cause == null) {
            return null;
        }
        StringWriter writer = new StringWriter();
        cause.printStackTrace(new PrintWriter(writer));
        return writer.toString();
    }

    protected byte[] serialize(Object value) {
        if (serializer == null || value == null) {
            return null;
        }
        try {
            return serializer.serialize(value);
        } catch (Exception e) {
            if (e.getCause() instanceof NotSerializableException) {
                LOG.warn("task data of type {} is not serializable — implement java.io.Serializable", value.getClass().getName());
            } else {
                LOG.error("serialization failed for {}", value.getClass(), e);
            }
            return null;
        }
    }

}
