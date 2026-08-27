package com.favrit.dbschedulerlog;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.function.Consumer;

import static com.favrit.dbschedulerlog.jdbc.JdbcLogRepository.DEFAULT_TABLE_NAME;

public class DbUtils {

    public static void clearTables(DataSource dataSource) {
        try (Connection c = dataSource.getConnection();
             Statement s = c.createStatement()) {
            s.executeUpdate("delete from " + DEFAULT_TABLE_NAME);
            if (!c.getAutoCommit()) c.commit();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public static Consumer<DataSource> runSqlResource(String resource) {
        return dataSource -> {
            String sql;
            try (InputStream in = DbUtils.class.getResourceAsStream(resource)) {
                if (in == null) {
                    throw new IllegalArgumentException("SQL resource not found: " + resource);
                }
                sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            try (Connection c = dataSource.getConnection();
                 Statement s = c.createStatement()) {
                // execute() rather than executeUpdate() so scripts containing
                // SELECT-style calls (e.g. pg_partman's create_parent) work.
                s.execute(sql);
                if (!c.getAutoCommit()) c.commit();
            } catch (SQLException e) {
                throw new RuntimeException(e);
            }
        };
    }

    public static int countExecutions(DataSource dataSource) {
        try (Connection c = dataSource.getConnection();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("select count(*) from " + DEFAULT_TABLE_NAME)) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }
}
