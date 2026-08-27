package com.favrit.dbschedulerlog.boot;

import com.github.kagkarlsson.scheduler.boot.autoconfigure.DbSchedulerAutoConfiguration;
import com.github.kagkarlsson.scheduler.boot.autoconfigure.DbSchedulerMetricsAutoConfiguration;
import com.github.kagkarlsson.scheduler.stats.StatsRegistry;
import com.favrit.dbschedulerlog.LogRepository;
import com.favrit.dbschedulerlog.boot.autoconfigure.DbSchedulerLogAutoConfiguration;
import com.favrit.dbschedulerlog.boot.autoconfigure.DbSchedulerLogMetricAutoConfiguration;
import com.favrit.dbschedulerlog.jdbc.IdProvider;
import com.favrit.dbschedulerlog.stats.LogStatsMicrometerRegistry;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceInitializationAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import javax.sql.DataSource;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;


public class DbSchedulerLogAutoConfigurationTest {
    private static final Logger log = LoggerFactory.getLogger(DbSchedulerLogAutoConfigurationTest.class);
    private final ApplicationContextRunner ctxRunner;

    public DbSchedulerLogAutoConfigurationTest() {
        ctxRunner = new ApplicationContextRunner()
            .withPropertyValues(
                "spring.application.name=db-scheduler-boot-starter-test",
                "spring.profiles.active=integration-test"
            )
            // Autoconfig no longer provides a default IdProvider — the consumer
            // wires one. Supply a monotonic counter for this test.
            .withBean(IdProvider.class, () -> new AtomicLong()::incrementAndGet)
            .withConfiguration(AutoConfigurations.of(
                DataSourceAutoConfiguration.class,
                DataSourceInitializationAutoConfiguration.class,
                MetricsAutoConfiguration.class,
                CompositeMeterRegistryAutoConfiguration.class,
                DbSchedulerMetricsAutoConfiguration.class,
                DbSchedulerAutoConfiguration.class,
                DbSchedulerLogMetricAutoConfiguration.class,
                DbSchedulerLogAutoConfiguration.class
            ));
    }

    @Test
    public void it_should_initialize() {
        ctxRunner.run((AssertableApplicationContext ctx) -> {
            assertThat(ctx).hasSingleBean(DataSource.class);
            assertThat(ctx).hasSingleBean(LogRepository.class);
            assertThat(ctx).hasSingleBean(IdProvider.class);
            assertThat(ctx).hasSingleBean(StatsRegistry.class);

            assertThat(ctx.getBean(StatsRegistry.class)).isInstanceOf(LogStatsMicrometerRegistry.class);
        });
    }
}
