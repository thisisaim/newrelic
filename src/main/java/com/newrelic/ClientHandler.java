package com.newrelic;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Socket;
import java.util.regex.Pattern;

/**
 * Handles an individual client connection.
 *
 * Reads lines from the client, validates input format, and processes valid numbers.
 * Invalid input causes immediate connection closure without response (Requirement #8).
 */
public class ClientHandler implements Runnable {

    /**
     * Pattern for validating exactly 9 decimal digits (Requirement #3)
     */
    private static final Pattern NINE_DIGIT_PATTERN = Pattern.compile("^\\d{9}$");

    /**
     * Termination command (Requirement #10)
     */
    private static final String TERMINATE_COMMAND = "terminate";

    /**
     * Client socket connection
     */
    private final Socket clientSocket;

    /**
     * Number registry for duplicate detection
     */
    private final NumberRegistry registry;

    /**
     * File logger for writing unique numbers
     */
    private final FileLogger fileLogger;

    /**
     * Callback to trigger server shutdown on "terminate" command
     */
    private final Runnable shutdownCallback;

    /**
     * Client identifier for logging
     */
    private final int clientId;

    /**
     * Creates a new ClientHandler.
     *
     * @param clientSocket the client socket connection
     * @param registry the number registry
     * @param fileLogger the file logger
     * @param shutdownCallback callback to invoke on "terminate" command
     * @param clientId unique identifier for this client
     */
    public ClientHandler(Socket clientSocket, NumberRegistry registry,
                         FileLogger fileLogger, Runnable shutdownCallback, int clientId) {
        this.clientSocket = clientSocket;
        this.registry = registry;
        this.fileLogger = fileLogger;
        this.shutdownCallback = shutdownCallback;
        this.clientId = clientId;
    }

    /**
     * Handles the client connection.
     * Reads lines until connection closes, "terminate" command, or invalid input.
     */
    @Override
    public void run() {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(clientSocket.getInputStream()))) {

            String line;
            while ((line = reader.readLine()) != null) {
                // Check for termination command (Requirement #10)
                if (TERMINATE_COMMAND.equals(line)) {
                    handleTerminateCommand();
                    return;
                }

                // Validate input format (Requirement #3, #4)
                if (!isValidInput(line)) {
                    // Invalid input - close connection immediately without comment (Requirement #8)
                    return;
                }

                // Parse number (leading zeros are automatically handled by parseInt)
                int number = Integer.parseInt(line);

                // Register number and check if unique
                boolean isUnique = registry.registerNumber(number);

                // Only log unique numbers (Requirement #7)
                if (isUnique) {
                    fileLogger.logNumber(number);
                }
            }

        } catch (IOException e) {
            // Connection error - close silently
        } finally {
            closeConnection();
        }
    }

    /**
     * Validates input line format.
     * Must be exactly 9 decimal digits (Requirement #3, #4).
     *
     * @param line the input line
     * @return true if valid, false otherwise
     */
    private boolean isValidInput(String line) {
        if (line == null) {
            return false;
        }
        return NINE_DIGIT_PATTERN.matcher(line).matches();
    }

    /**
     * Handles the "terminate" command.
     * Triggers server shutdown (Requirement #10).
     */
    private void handleTerminateCommand() {
        shutdownCallback.run();
    }

    /**
     * Closes the client connection.
     */
    private void closeConnection() {
        try {
            if (clientSocket != null && !clientSocket.isClosed()) {
                clientSocket.close();
            }
        } catch (IOException e) {
            // Ignore errors during close
        }
    }
}
