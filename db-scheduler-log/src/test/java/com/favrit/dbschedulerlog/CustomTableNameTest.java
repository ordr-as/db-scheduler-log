package com.favrit.dbschedulerlog;

import com.github.kagkarlsson.jdbc.JdbcRunner;
import com.github.kagkarlsson.jdbc.RowMapper;
import com.github.kagkarlsson.scheduler.serializer.JavaSerializer;
import com.github.kagkarlsson.scheduler.task.Execution;
import com.github.kagkarlsson.scheduler.task.ExecutionComplete;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import com.favrit.dbschedulerlog.compatibility.CompatibilityTest;
import com.favrit.dbschedulerlog.jdbc.IdProvider;
import com.favrit.dbschedulerlog.jdbc.JdbcLogRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

import static com.github.kagkarlsson.jdbc.PreparedStatementSetter.NOOP;
import static java.time.temporal.ChronoUnit.MILLIS;

public class CustomTableNameTest {

    private static final String CUSTOM_TABLENAME = "custom_tablename_logs";

    @RegisterExtension
    public EmbeddedPostgresqlExtension DB = new EmbeddedPostgresqlExtension();

    private JdbcLogRepository logRepository;

    @BeforeEach
    public void setUp() {
        IdProvider idProvider = new AtomicLong()::incrementAndGet;
        logRepository = new JdbcLogRepository(DB.getDataSource(), new JavaSerializer(), CUSTOM_TABLENAME, idProvider);

        DbUtils.runSqlResource("postgresql_custom_tablename.sql").accept(DB.getDataSource());
    }

    @Test
    public void can_customize_table_name() {
        Instant now = Instant.now().truncatedTo(MILLIS);
        final Execution execution = new Execution(now, new TaskInstance("taskName", "213456", new CompatibilityTest.SampleData("sample", 1234L)), true, "pickedBy", now, now, 0, now, 1);
        final ExecutionComplete complete = ExecutionComplete.success(execution, now.minusMillis(10_000), now);


        logRepository.createIfNotExists(ExecutionLog.from(complete));

        JdbcRunner jdbcRunner = new JdbcRunner(DB.getDataSource());
        jdbcRunner.query("SELECT count(1) AS number_of_tasks FROM " + CUSTOM_TABLENAME, NOOP, (RowMapper<Integer>) rs -> rs.getInt("number_of_tasks"));

    }

    @AfterEach
    public void tearDown() {
        new JdbcRunner(DB.getDataSource()).execute("DROP TABLE " + CUSTOM_TABLENAME, NOOP);
    }

}
