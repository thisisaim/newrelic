package com.newrelic;

import java.util.BitSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Thread-safe registry for tracking unique and duplicate numbers.
 *
 * Uses a BitSet for O(1) duplicate detection across the full range of 9-digit numbers
 * (000000000 to 999999999). Memory footprint is approximately 120MB.
 *
 * This class is optimized for high-throughput concurrent access with minimal lock contention.
 */
public class NumberRegistry {

    /**
     * Maximum value for a 9-digit number (999,999,999)
     */
    private static final int MAX_NUMBER = 1_000_000_000;

    /**
     * BitSet to track which numbers have been seen.
     * Index corresponds to the number value (e.g., index 123456789 = number 123456789)
     */
    private final BitSet uniqueNumbers;

    /**
     * Total count of unique numbers received across all time
     */
    private final AtomicInteger totalUniqueCount;

    /**
     * Total count of duplicate numbers received across all time
     */
    private final AtomicInteger totalDuplicateCount;

    /**
     * Count of unique numbers received since last report
     */
    private final AtomicInteger intervalUniqueCount;

    /**
     * Count of duplicate numbers received since last report
     */
    private final AtomicInteger intervalDuplicateCount;

    /**
     * Read-write lock to protect BitSet access while allowing concurrent reads
     */
    private final ReadWriteLock lock;

    /**
     * Creates a new NumberRegistry.
     */
    public NumberRegistry() {
        this.uniqueNumbers = new BitSet(MAX_NUMBER);
        this.totalUniqueCount = new AtomicInteger(0);
        this.totalDuplicateCount = new AtomicInteger(0);
        this.intervalUniqueCount = new AtomicInteger(0);
        this.intervalDuplicateCount = new AtomicInteger(0);
        this.lock = new ReentrantReadWriteLock();
    }

    /**
     * Registers a number and determines if it's unique or a duplicate.
     *
     * @param number the 9-digit number to register (0-999999999)
     * @return true if the number is unique (first time seen), false if duplicate
     * @throws IllegalArgumentException if number is outside valid range
     */
    public boolean registerNumber(int number) {
        if (number < 0 || number >= MAX_NUMBER) {
            throw new IllegalArgumentException("Number must be between 0 and 999999999");
        }

        lock.writeLock().lock();
        try {
            // Check if number has been seen before
            boolean isUnique = !uniqueNumbers.get(number);

            if (isUnique) {
                // Mark as seen
                uniqueNumbers.set(number);

                // Increment counters
                totalUniqueCount.incrementAndGet();
                intervalUniqueCount.incrementAndGet();

                return true;
            } else {
                // Duplicate found
                totalDuplicateCount.incrementAndGet();
                intervalDuplicateCount.incrementAndGet();

                return false;
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * Gets the total number of unique numbers received.
     *
     * @return total unique count
     */
    public int getTotalUniqueCount() {
        return totalUniqueCount.get();
    }

    /**
     * Gets the total number of duplicate numbers received.
     *
     * @return total duplicate count
     */
    public int getTotalDuplicateCount() {
        return totalDuplicateCount.get();
    }

    /**
     * Gets the number of unique numbers received since last interval reset.
     *
     * @return interval unique count
     */
    public int getIntervalUniqueCount() {
        return intervalUniqueCount.get();
    }

    /**
     * Gets the number of duplicate numbers received since last interval reset.
     *
     * @return interval duplicate count
     */
    public int getIntervalDuplicateCount() {
        return intervalDuplicateCount.get();
    }

    /**
     * Resets the interval counters to zero.
     * Called after each status report.
     */
    public void resetIntervalCounters() {
        intervalUniqueCount.set(0);
        intervalDuplicateCount.set(0);
    }
}
