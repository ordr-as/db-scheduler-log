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
package com.favrit.dbschedulerlog.boot.autoconfigure;

import com.github.kagkarlsson.scheduler.boot.autoconfigure.DbSchedulerAutoConfiguration;
import com.github.kagkarlsson.scheduler.boot.autoconfigure.DbSchedulerMetricsAutoConfiguration;
import com.github.kagkarlsson.scheduler.stats.StatsRegistry;
import com.github.kagkarlsson.scheduler.task.Task;
import io.micrometer.core.instrument.MeterRegistry;
import com.favrit.dbschedulerlog.LogRepository;
import com.favrit.dbschedulerlog.stats.LogStatsMicrometerRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration;
import org.springframework.context.annotation.Bean;

import java.util.List;

@AutoConfiguration(
    after = {
        MetricsAutoConfiguration.class,
        CompositeMeterRegistryAutoConfiguration.class,
        DbSchedulerLogAutoConfiguration.class
    },
    before = {DbSchedulerMetricsAutoConfiguration.class, DbSchedulerAutoConfiguration.class}
)
@ConditionalOnProperty(value = "db-scheduler-log.enabled", matchIfMissing = true)
public class DbSchedulerLogMetricAutoConfiguration {
    private final List<Task<?>> configuredTasks;

    public DbSchedulerLogMetricAutoConfiguration(List<Task<?>> configuredTasks) {
        this.configuredTasks = configuredTasks;
    }

    @ConditionalOnMissingBean(StatsRegistry.class)
    @Bean
    StatsRegistry micrometerLogStatsRegistry(MeterRegistry registry, LogRepository logRepository) {
        return new LogStatsMicrometerRegistry(registry, configuredTasks, logRepository);
    }
}

