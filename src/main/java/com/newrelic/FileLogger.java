package com.newrelic;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Asynchronous file logger that writes unique numbers to a log file.
 *
 * Uses a background thread with a blocking queue to decouple client handlers
 * from file I/O operations, improving throughput.
 *
 * Numbers are written with buffering for optimal performance.
 */
public class FileLogger implements Runnable, AutoCloseable {

    /**
     * Name of the log file
     */
    private static final String LOG_FILE_NAME = "numbers.log";

    /**
     * Buffer size for file writing (8KB)
     */
    private static final int BUFFER_SIZE = 8192;

    /**
     * Poison pill value to signal shutdown
     */
    private static final Integer POISON_PILL = -1;

    /**
     * Queue for numbers waiting to be written
     */
    private final BlockingQueue<Integer> writeQueue;

    /**
     * Flag indicating if the logger is running
     */
    private final AtomicBoolean running;

    /**
     * Background thread for writing
     */
    private Thread writerThread;

    /**
     * Creates a new FileLogger and clears/creates the log file.
     *
     * @throws IOException if the log file cannot be created or cleared
     */
    public FileLogger() throws IOException {
        this.writeQueue = new LinkedBlockingQueue<>();
        this.running = new AtomicBoolean(false);

        // Clear log file (Requirement #5)
        clearLogFile();
    }

    /**
     * Clears the log file, creating a new empty file.
     *
     * @throws IOException if file operations fail
     */
    private void clearLogFile() throws IOException {
        // Delete if exists, then create new empty file
        Files.deleteIfExists(Paths.get(LOG_FILE_NAME));
        Files.createFile(Paths.get(LOG_FILE_NAME));
    }

    /**
     * Starts the background writer thread.
     */
    public void start() {
        if (running.compareAndSet(false, true)) {
            writerThread = new Thread(this, "FileLogger-Thread");
            writerThread.start();
        }
    }

    /**
     * Submits a unique number to be written to the log file.
     * This method is non-blocking and returns immediately.
     *
     * @param number the unique number to log
     */
    public void logNumber(int number) {
        if (running.get()) {
            try {
                writeQueue.put(number);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * Background thread run method that processes the write queue.
     */
    @Override
    public void run() {
        try (BufferedWriter writer = new BufferedWriter(
                new FileWriter(LOG_FILE_NAME, true), BUFFER_SIZE)) {

            while (running.get() || !writeQueue.isEmpty()) {
                try {
                    // Wait up to 100ms for next number
                    Integer number = writeQueue.poll(100, TimeUnit.MILLISECONDS);

                    if (number == null) {
                        continue; // Timeout, check running flag again
                    }

                    if (number.equals(POISON_PILL)) {
                        break; // Shutdown signal
                    }

                    // Write number followed by newline (Requirements #6)
                    writer.write(String.valueOf(number));
                    writer.newLine();
                    writer.flush(); // Flush to ensure data is written immediately

                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

            // Flush any remaining buffered data
            writer.flush();

        } catch (IOException e) {
            System.err.println("Error writing to log file: " + e.getMessage());
        }
    }

    /**
     * Stops the file logger and flushes all pending writes.
     * Blocks until all queued numbers have been written.
     */
    @Override
    public void close() {
        if (running.compareAndSet(true, false)) {
            try {
                // Send poison pill to signal shutdown
                writeQueue.put(POISON_PILL);

                // Wait for writer thread to finish
                if (writerThread != null) {
                    writerThread.join(5000); // Wait up to 5 seconds
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * Gets the size of the write queue (for monitoring/testing).
     *
     * @return number of items waiting to be written
     */
    public int getQueueSize() {
        return writeQueue.size();
    }
}
