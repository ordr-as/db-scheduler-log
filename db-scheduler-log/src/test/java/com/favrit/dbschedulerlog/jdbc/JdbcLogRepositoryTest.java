package com.favrit.dbschedulerlog.jdbc;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// Replaces the previous CustomTableNameTest which spun up embedded Postgres
// solely to verify the constructor's tableName argument reached the SQL. This
// asserts the same thing directly against the prepared statement string — no
// database, no test scaffolding.
class JdbcLogRepositoryTest {

    @Test
    void custom_table_name_flows_into_insert_sql() {
        JdbcLogRepository repo = new JdbcLogRepository(
            "my_custom_table", null, null, null, () -> 1L
        );

        assertThat(repo.insertSql).contains("insert into my_custom_table");
    }

    @Test
    void default_table_name_flows_into_insert_sql() {
        JdbcLogRepository repo = new JdbcLogRepository(
            JdbcLogRepository.DEFAULT_TABLE_NAME, null, null, null, () -> 1L
        );

        assertThat(repo.insertSql).contains("insert into scheduled_execution_logs");
    }
}
