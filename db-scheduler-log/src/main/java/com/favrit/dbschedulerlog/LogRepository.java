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
package com.favrit.dbschedulerlog;

public interface LogRepository {

    /**
     * Insert an execution log row. Implementations catch and log DB errors so
     * the caller (typically a {@code StatsRegistry} callback running inside a
     * fire-and-forget executor) never sees an exception — a dropped log row
     * must not fail the scheduler's task pipeline.
     */
    void insert(ExecutionLog log);
}
