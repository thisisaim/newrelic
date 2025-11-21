package com.newrelic;

import java.io.IOException;

/**
 * Main application entry point for the Number Server.
 *
 * Starts the TCP server and handles shutdown.
 */
public class Application {

    /**
     * Main method - starts the Number Server.
     *
     * @param args command line arguments (not used)
     */
    public static void main(String[] args) {
        NumberServer server = new NumberServer();

        // Add shutdown hook for clean shutdown on Ctrl+C
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\nShutdown hook triggered...");
            server.shutdown();
        }, "ShutdownHook"));

        try {
            // Start the server (blocks until shutdown)
            server.start();
        } catch (IOException e) {
            System.err.println("Failed to start server: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }
}
