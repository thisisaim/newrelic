package com.newrelic;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Prints status reports to standard output every 10 seconds.
 *
 * Reports include:
 * - Unique numbers received since last report
 * - Duplicate numbers received since last report
 * - Total unique numbers received (cumulative)
 *
 * Example output: "Received 50 unique numbers, 2 duplicates. Unique total: 567231"
 */
public class StatusReporter implements AutoCloseable {

    /**
     * Interval between reports in seconds (Requirement #9)
     */
    private static final int REPORT_INTERVAL_SECONDS = 10;

    /**
     * Number registry to read statistics from
     */
    private final NumberRegistry registry;

    /**
     * Scheduled executor for periodic reporting
     */
    private final ScheduledExecutorService scheduler;

    /**
     * Creates a new StatusReporter.
     *
     * @param registry the NumberRegistry to read statistics from
     */
    public StatusReporter(NumberRegistry registry) {
        this.registry = registry;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "StatusReporter-Thread");
            t.setDaemon(true); // Don't prevent JVM shutdown
            return t;
        });
    }

    /**
     * Starts the status reporter with periodic reports every 10 seconds.
     */
    public void start() {
        scheduler.scheduleAtFixedRate(
                this::printReport,
                REPORT_INTERVAL_SECONDS,
                REPORT_INTERVAL_SECONDS,
                TimeUnit.SECONDS
        );
    }

    /**
     * Prints the status report to standard output.
     *
     * Format (Requirement #9.iv):
     * "Received X unique numbers, Y duplicates. Unique total: Z"
     */
    private void printReport() {
        int intervalUnique = registry.getIntervalUniqueCount();
        int intervalDuplicates = registry.getIntervalDuplicateCount();
        int totalUnique = registry.getTotalUniqueCount();

        // Print report in exact format specified by requirements
        System.out.printf("Received %d unique numbers, %d duplicates. Unique total: %d%n",
                intervalUnique, intervalDuplicates, totalUnique);

        // Reset interval counters for next period
        registry.resetIntervalCounters();
    }

    /**
     * Stops the status reporter and prints a final report.
     */
    @Override
    public void close() {
        // Print final report before shutting down
        printReport();

        // Shutdown scheduler
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(1, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
