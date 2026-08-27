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
package com.favrit.dbschedulerlog.stats;

import com.github.kagkarlsson.scheduler.stats.MicrometerStatsRegistry;
import com.github.kagkarlsson.scheduler.task.ExecutionComplete;
import com.github.kagkarlsson.scheduler.task.Task;
import io.micrometer.core.instrument.MeterRegistry;
import com.favrit.dbschedulerlog.ExecutionLog;
import com.favrit.dbschedulerlog.LogRepository;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LogStatsMicrometerRegistry extends MicrometerStatsRegistry implements AutoCloseable {

    private final LogRepository logRepository;
    // Virtual-thread-per-task executor: unbounded but cheap, matches the I/O-
    // bound nature of the JDBC insert. Spring calls close() on shutdown, which
    // waits for in-flight writes so we don't drop the tail of the log queue.
    private final ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor();

    public LogStatsMicrometerRegistry(MeterRegistry meterRegistry, List<? extends Task<?>> expectedTasks, LogRepository logRepository) {
        super(meterRegistry, expectedTasks);
        this.logRepository = logRepository;
    }

    @Override
    public void registerSingleCompletedExecution(ExecutionComplete completeEvent) {
        super.registerSingleCompletedExecution(completeEvent);
        executorService.submit(() -> logRepository.createIfNotExists(ExecutionLog.from(completeEvent)));
    }

    @Override
    public void close() {
        executorService.close();
    }
}
