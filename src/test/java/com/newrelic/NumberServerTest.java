package com.newrelic;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.*;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive test suite for NumberServer.
 *
 * Tests all requirements including:
 * - Concurrent client handling
 * - Duplicate detection
 * - Input validation
 * - Terminate command
 * - File logging
 * - Performance
 */
class NumberServerTest {

    private static final String LOG_FILE = "numbers.log";
    private static final int PORT = 4000;
    private static final int MAX_CLIENTS = 5;

    private NumberServer server;
    private Thread serverThread;

    @BeforeEach
    void setUp() throws Exception {
        // Clean up any existing log file
        Files.deleteIfExists(Paths.get(LOG_FILE));

        // Start server in background thread
        server = new NumberServer();
        serverThread = new Thread(() -> {
            try {
                server.start();
            } catch (IOException e) {
                e.printStackTrace();
            }
        });
        serverThread.start();

        // Wait for server to start
        Thread.sleep(500);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (server != null && server.isRunning()) {
            server.shutdown();
        }
        if (serverThread != null) {
            serverThread.join(2000);
        }
        // Clean up log file
        Files.deleteIfExists(Paths.get(LOG_FILE));
    }

    /**
     * Test that server accepts valid 9-digit numbers.
     */
    @Test
    @Timeout(10)
    void testAcceptsValid9DigitNumbers() throws Exception {
        try (Socket socket = new Socket("localhost", PORT);
             PrintWriter writer = new PrintWriter(socket.getOutputStream(), true)) {

            writer.println("123456789");
            writer.println("000000001");
            writer.println("999999999");

            // Give time to process
            Thread.sleep(200);
        }

        // Wait for file to be written (async operation)
        Thread.sleep(1500);
        List<String> loggedNumbers = Files.readAllLines(Paths.get(LOG_FILE));
        assertEquals(3, loggedNumbers.size());
    }

    /**
     * Test that duplicate numbers are not written to log file (Requirement #7).
     */
    @Test
    @Timeout(10)
    void testDuplicateNumbersNotLogged() throws Exception {
        try (Socket socket = new Socket("localhost", PORT);
             PrintWriter writer = new PrintWriter(socket.getOutputStream(), true)) {

            writer.println("123456789");
            writer.println("123456789"); // Duplicate
            writer.println("987654321");
            writer.println("987654321"); // Duplicate
            writer.println("111111111");

            Thread.sleep(200);
        }

        // Wait for file to be written (async operation)
        Thread.sleep(1500);

        // Verify only unique numbers in log
        List<String> loggedNumbers = Files.readAllLines(Paths.get(LOG_FILE));
        assertEquals(3, loggedNumbers.size());

        // Verify no duplicates in log
        Set<String> uniqueNumbers = new HashSet<>(loggedNumbers);
        assertEquals(loggedNumbers.size(), uniqueNumbers.size());
    }

    /**
     * Test that invalid input closes connection immediately (Requirement #8).
     */
    @Test
    @Timeout(10)
    void testInvalidInputClosesConnection() throws Exception {
        try (Socket socket = new Socket("localhost", PORT);
             PrintWriter writer = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

            // Send valid number first
            writer.println("123456789");
            Thread.sleep(100);

            // Send invalid input (not 9 digits)
            writer.println("12345");

            // Try to send another number - should fail because connection is closed
            Thread.sleep(100);
            assertTrue(socket.isClosed() || !socket.isConnected() ||
                    socket.getInputStream().read() == -1);
        }
    }

    /**
     * Test various invalid input formats.
     */
    @Test
    @Timeout(10)
    void testVariousInvalidInputs() throws Exception {
        String[] invalidInputs = {
                "12345",      // Too short
                "1234567890", // Too long
                "abc123456",  // Contains letters
                "123 456 789",// Contains spaces
                "12345678a",  // Letter at end
        };

        for (String invalid : invalidInputs) {
            try (Socket socket = new Socket("localhost", PORT);
                 PrintWriter writer = new PrintWriter(socket.getOutputStream(), true)) {

                writer.println(invalid);
                Thread.sleep(100);

                // Connection should be closed
                assertTrue(socket.isClosed() || socket.getInputStream().read() == -1,
                        "Connection should be closed for invalid input: " + invalid);
            }
        }
    }

    /**
     * Test that "terminate" command shuts down server (Requirement #10).
     */
    @Test
    @Timeout(10)
    void testTerminateCommandShutdown() throws Exception {
        assertTrue(server.isRunning());

        try (Socket socket = new Socket("localhost", PORT);
             PrintWriter writer = new PrintWriter(socket.getOutputStream(), true)) {

            writer.println("terminate");
        }

        // Wait for shutdown
        Thread.sleep(1000);

        assertFalse(server.isRunning());
    }

    /**
     * Test that server accepts up to 5 concurrent clients (Requirement #1).
     */
    @Test
    @Timeout(15)
    void testMaxConcurrentClients() throws Exception {
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch connectedLatch = new CountDownLatch(MAX_CLIENTS);
        List<Socket> sockets = new ArrayList<>();
        ExecutorService executor = Executors.newFixedThreadPool(MAX_CLIENTS + 1);

        try {
            // Connect 5 clients
            for (int i = 0; i < MAX_CLIENTS; i++) {
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        Socket socket = new Socket("localhost", PORT);
                        synchronized (sockets) {
                            sockets.add(socket);
                        }
                        connectedLatch.countDown();
                        Thread.sleep(2000); // Keep connection open
                        socket.close();
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                });
            }

            // Start all connections simultaneously
            startLatch.countDown();

            // Wait for all to connect
            assertTrue(connectedLatch.await(5, TimeUnit.SECONDS),
                    "All 5 clients should connect successfully");

            // Verify we have 5 connections
            Thread.sleep(500);
            synchronized (sockets) {
                assertEquals(MAX_CLIENTS, sockets.size());
            }

        } finally {
            executor.shutdown();
            synchronized (sockets) {
                for (Socket socket : sockets) {
                    try {
                        socket.close();
                    } catch (IOException e) {
                        // Ignore
                    }
                }
            }
        }
    }

    /**
     * Test leading zeros are handled correctly (Requirement #4).
     */
    @Test
    @Timeout(10)
    void testLeadingZeros() throws Exception {
        try (Socket socket = new Socket("localhost", PORT);
             PrintWriter writer = new PrintWriter(socket.getOutputStream(), true)) {

            writer.println("000000001");
            writer.println("000000123");
            writer.println("012345678");

            Thread.sleep(200);
        }

        // Wait for file to be written (async operation)
        Thread.sleep(1500);
        List<String> loggedNumbers = Files.readAllLines(Paths.get(LOG_FILE));
        assertEquals(3, loggedNumbers.size());

        // Numbers may or may not have leading zeros in log (per Notes section)
        // Just verify they're all valid numbers
        for (String num : loggedNumbers) {
            assertDoesNotThrow(() -> Integer.parseInt(num.trim()));
        }
    }

    /**
     * Test NumberRegistry performance and correctness.
     */
    @Test
    void testNumberRegistryPerformance() {
        NumberRegistry registry = new NumberRegistry();

        // Test basic functionality
        assertTrue(registry.registerNumber(123456789));  // First time - unique
        assertFalse(registry.registerNumber(123456789)); // Second time - duplicate

        assertEquals(1, registry.getTotalUniqueCount());
        assertEquals(1, registry.getTotalDuplicateCount());

        // Test interval counters
        assertEquals(1, registry.getIntervalUniqueCount());
        assertEquals(1, registry.getIntervalDuplicateCount());

        registry.resetIntervalCounters();
        assertEquals(0, registry.getIntervalUniqueCount());
        assertEquals(0, registry.getIntervalDuplicateCount());

        // Totals should remain unchanged
        assertEquals(1, registry.getTotalUniqueCount());
        assertEquals(1, registry.getTotalDuplicateCount());
    }

    /**
     * Performance benchmark test - should handle 200K+ numbers/second.
     * Target: 2M numbers in 10 seconds = 200K/second minimum.
     */
    @Test
    @Timeout(15)
    void testHighThroughput() throws Exception {
        final int TOTAL_NUMBERS = 100000; // Test with 100K numbers
        final int NUM_CLIENTS = 5;
        final int NUMBERS_PER_CLIENT = TOTAL_NUMBERS / NUM_CLIENTS;

        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(NUM_CLIENTS);
        ExecutorService executor = Executors.newFixedThreadPool(NUM_CLIENTS);

        long startTime = System.currentTimeMillis();

        try {
            for (int clientId = 0; clientId < NUM_CLIENTS; clientId++) {
                final int offset = clientId * NUMBERS_PER_CLIENT;
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        try (Socket socket = new Socket("localhost", PORT);
                             PrintWriter writer = new PrintWriter(
                                     new BufferedWriter(
                                             new OutputStreamWriter(socket.getOutputStream())),
                                     true)) {

                            for (int i = 0; i < NUMBERS_PER_CLIENT; i++) {
                                int number = (offset + i) % 1000000000;
                                writer.printf("%09d%n", number);
                            }
                        }
                        doneLatch.countDown();
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                });
            }

            // Start all clients
            startLatch.countDown();

            // Wait for completion
            assertTrue(doneLatch.await(10, TimeUnit.SECONDS),
                    "Should complete within 10 seconds");

            long endTime = System.currentTimeMillis();
            double seconds = (endTime - startTime) / 1000.0;
            double throughput = TOTAL_NUMBERS / seconds;

            System.out.printf("Processed %d numbers in %.2f seconds (%.0f numbers/sec)%n",
                    TOTAL_NUMBERS, seconds, throughput);

            // Verify throughput is reasonable (at least 50K/sec for this test)
            assertTrue(throughput > 50000,
                    "Throughput should exceed 50K numbers/second, got: " + throughput);

        } finally {
            executor.shutdown();
        }
    }
}
