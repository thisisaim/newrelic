package com.newrelic;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Main TCP server that accepts connections from clients and processes 9-digit numbers.
 *
 * Key features:
 * - Listens on port 4000
 * - Accepts up to 5 concurrent clients
 * - De-duplicates numbers and writes unique ones to numbers.log
 * - Reports statistics every 10 seconds
 * - Supports "terminate" command for clean shutdown
 */
public class NumberServer implements AutoCloseable {

    /**
     * TCP port to listen on (Requirement #1)
     */
    private static final int PORT = 4000;

    /**
     * Maximum concurrent clients (Requirement #1)
     */
    private static final int MAX_CONCURRENT_CLIENTS = 5;

    /**
     * Server socket for accepting connections
     */
    private ServerSocket serverSocket;

    /**
     * Thread pool for handling client connections
     */
    private ExecutorService clientExecutor;

    /**
     * Semaphore to limit concurrent clients
     */
    private Semaphore clientSemaphore;

    /**
     * Number registry for duplicate detection
     */
    private NumberRegistry registry;

    /**
     * File logger for writing unique numbers
     */
    private FileLogger fileLogger;

    /**
     * Status reporter for periodic output
     */
    private StatusReporter statusReporter;

    /**
     * Flag indicating if server is running
     */
    private final AtomicBoolean running;

    /**
     * Counter for assigning client IDs
     */
    private final AtomicInteger clientIdCounter;

    /**
     * Creates a new NumberServer.
     */
    public NumberServer() {
        this.running = new AtomicBoolean(false);
        this.clientIdCounter = new AtomicInteger(0);
    }

    /**
     * Starts the number server.
     * Initializes all components and begins accepting client connections.
     *
     * @throws IOException if server socket cannot be created or log file cannot be initialized
     */
    public void start() throws IOException {
        if (running.compareAndSet(false, true)) {
            initialize();
            System.out.println("Number Server listening on port " + PORT + "...");
            acceptConnections();
        }
    }

    /**
     * Initializes all server components.
     *
     * @throws IOException if initialization fails
     */
    private void initialize() throws IOException {
        // Create server socket
        serverSocket = new ServerSocket(PORT);

        // Initialize thread pool for client handlers
        clientExecutor = Executors.newFixedThreadPool(MAX_CONCURRENT_CLIENTS,
                r -> new Thread(r, "ClientHandler-" + clientIdCounter.incrementAndGet()));

        // Semaphore to enforce concurrent client limit
        clientSemaphore = new Semaphore(MAX_CONCURRENT_CLIENTS);

        // Initialize number registry
        registry = new NumberRegistry();

        // Initialize and start file logger
        fileLogger = new FileLogger();
        fileLogger.start();

        // Initialize and start status reporter
        statusReporter = new StatusReporter(registry);
        statusReporter.start();
    }

    /**
     * Main loop that accepts client connections.
     */
    private void acceptConnections() {
        while (running.get()) {
            try {
                // Wait for available client slot
                clientSemaphore.acquire();

                // Accept client connection (blocking)
                Socket clientSocket = serverSocket.accept();

                // Check if we're still running (might have been shut down while waiting)
                if (!running.get()) {
                    clientSocket.close();
                    clientSemaphore.release();
                    break;
                }

                // Get client ID
                int clientId = clientIdCounter.incrementAndGet();

                // Submit client handler to thread pool
                clientExecutor.submit(() -> {
                    try {
                        ClientHandler handler = new ClientHandler(
                                clientSocket,
                                registry,
                                fileLogger,
                                this::shutdown,
                                clientId
                        );
                        handler.run();
                    } finally {
                        // Release semaphore when client disconnects
                        clientSemaphore.release();
                    }
                });

            } catch (SocketException e) {
                // Socket closed during shutdown - this is expected
                if (running.get()) {
                    System.err.println("Socket error: " + e.getMessage());
                }
                break;
            } catch (IOException e) {
                System.err.println("Error accepting connection: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    /**
     * Initiates server shutdown.
     * Called when "terminate" command is received (Requirement #10).
     */
    public void shutdown() {
        if (running.compareAndSet(true, false)) {
            System.out.println("Shutdown initiated...");

            // Close server socket to stop accepting new connections
            try {
                if (serverSocket != null && !serverSocket.isClosed()) {
                    serverSocket.close();
                }
            } catch (IOException e) {
                // Ignore
            }

            // Shutdown components in reverse order
            shutdownComponents();
        }
    }

    /**
     * Shuts down all server components cleanly.
     */
    private void shutdownComponents() {
        // Stop status reporter and print final report
        if (statusReporter != null) {
            statusReporter.close();
        }

        // Shutdown client executor and wait for handlers to complete
        if (clientExecutor != null) {
            clientExecutor.shutdown();
            try {
                if (!clientExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                    clientExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                clientExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }

        // Close file logger and flush pending writes
        if (fileLogger != null) {
            fileLogger.close();
        }

        System.out.println("Shutdown complete.");
    }

    /**
     * Closes the server and releases resources.
     */
    @Override
    public void close() {
        shutdown();
    }

    /**
     * Checks if the server is currently running.
     *
     * @return true if running, false otherwise
     */
    public boolean isRunning() {
        return running.get();
    }
}
