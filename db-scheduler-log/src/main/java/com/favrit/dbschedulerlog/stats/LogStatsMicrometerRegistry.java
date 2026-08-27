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
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import com.favrit.dbschedulerlog.ExecutionLog;
import com.favrit.dbschedulerlog.LogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class LogStatsMicrometerRegistry extends MicrometerStatsRegistry implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(LogStatsMicrometerRegistry.class);

    // Bounded drain window on shutdown. Matches Spring Boot's default
    // spring.lifecycle.timeout-per-shutdown-phase (30s). If in-flight writes
    // don't drain in this time, we force-shutdown to let the JVM exit rather
    // than hang indefinitely on a stuck DB.
    private static final Duration SHUTDOWN_TIMEOUT = Duration.ofSeconds(30);

    private final LogRepository logRepository;
    // Virtual-thread-per-task executor: unbounded but cheap, matches the I/O-
    // bound nature of the JDBC insert. Bounded shutdown lives in close().
    private final ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor();
    private final Counter shutdownDropped;

    public LogStatsMicrometerRegistry(MeterRegistry meterRegistry, List<? extends Task<?>> expectedTasks, LogRepository logRepository) {
        super(meterRegistry, expectedTasks);
        this.logRepository = logRepository;
        this.shutdownDropped = Counter.builder("db.scheduler.log.shutdown.dropped")
            .description("Log rows discarded when the executor forced shutdown due to drain timeout")
            .register(meterRegistry);
    }

    @Override
    public void registerSingleCompletedExecution(ExecutionComplete completeEvent) {
        super.registerSingleCompletedExecution(completeEvent);
        executorService.submit(() -> logRepository.insert(ExecutionLog.from(completeEvent)));
    }

    /**
     * Graceful shutdown for Spring Boot 4's bean-destroy phase. Spring calls
     * {@code close()} automatically on any {@link AutoCloseable} bean during
     * context shutdown, ordered after all {@code SmartLifecycle.stop()} calls —
     * so by the time we get here db-scheduler has already stopped submitting
     * new completions, and we only need to drain what's in flight.
     *
     * <p>Unlike {@link ExecutorService#close()} on a virtual-thread executor,
     * which waits {@code Long.MAX_VALUE} ns for the drain, this bounds the
     * wait at {@link #SHUTDOWN_TIMEOUT} and force-shuts down on timeout.
     * That trades a small tail of dropped log rows for a JVM that can actually
     * exit when the database is unresponsive.
     */
    @Override
    public void close() {
        executorService.shutdown();
        try {
            if (!executorService.awaitTermination(SHUTDOWN_TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
                int dropped = executorService.shutdownNow().size();
                shutdownDropped.increment(dropped);
                LOG.warn("Log-write executor did not drain within {}; forcing shutdown ({} queued task(s) dropped)",
                    SHUTDOWN_TIMEOUT, dropped);
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
