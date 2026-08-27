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
package com.favrit.dbschedulerlog.boot.config;

import com.favrit.dbschedulerlog.jdbc.JdbcLogRepository;
import org.springframework.boot.context.properties.ConfigurationProperties;

// db-scheduler-log.enabled is honored via @ConditionalOnProperty on the
// auto-configuration classes and does not need a field here.
@ConfigurationProperties("db-scheduler-log")
public class DbSchedulerLogProperties {
    /**
     * Name of the table used to log executions. Must match the database. Change
     * name in the table definitions accordingly when creating or modifying the
     * table.
     */
    private String tableName = JdbcLogRepository.DEFAULT_TABLE_NAME;

    public String getTableName() {
        return tableName;
    }

    public void setTableName(final String tableName) {
        this.tableName = tableName;
    }
}
