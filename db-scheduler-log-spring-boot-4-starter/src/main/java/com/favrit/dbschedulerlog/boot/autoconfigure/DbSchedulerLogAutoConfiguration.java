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

import com.github.kagkarlsson.scheduler.boot.config.DbSchedulerCustomizer;
import com.favrit.dbschedulerlog.LogRepository;
import com.favrit.dbschedulerlog.boot.config.DbSchedulerLogProperties;
import com.favrit.dbschedulerlog.jdbc.IdProvider;
import com.favrit.dbschedulerlog.jdbc.JdbcLogRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Bean;

import javax.sql.DataSource;

@AutoConfiguration(after = DataSourceAutoConfiguration.class)
@EnableConfigurationProperties(DbSchedulerLogProperties.class)
@AutoConfigurationPackage
@ConditionalOnBean(DataSource.class)
@ConditionalOnProperty(value = "db-scheduler-log.enabled", matchIfMissing = true)
public class DbSchedulerLogAutoConfiguration {
    private final DbSchedulerLogProperties config;
    private final DataSource existingDataSource;

    public DbSchedulerLogAutoConfiguration(DbSchedulerLogProperties config, DataSource dataSource) {
        this.config = config;
        this.existingDataSource = dataSource;
    }

    // No default IdProvider is auto-configured — the consumer must provide one
    // as a Spring @Bean. If none is present, context startup fails fast with a
    // clear "no qualifying bean of type IdProvider" message.
    //
    // No fallback Serializer either — if the consumer's DbSchedulerCustomizer
    // does not supply one, JdbcLogRepository writes null to task_data. That is
    // exactly what happens with a Void task type anyway.
    @ConditionalOnMissingBean(LogRepository.class)
    @Bean
    LogRepository logRepository(DbSchedulerCustomizer customizer, IdProvider idProvider) {
        return new JdbcLogRepository(existingDataSource, customizer.serializer().orElse(null), config.getTableName(), idProvider);
    }
}
