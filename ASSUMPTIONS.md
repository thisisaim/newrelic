# Design Assumptions and Decisions

This document outlines all assumptions made during the implementation of the Number Server application (Requirement #11).

## Input/Output Assumptions

### 1. Newline Sequences

**Assumption**: Server-native newline is `\n` (LF) on Unix/Linux/macOS and `\r\n` (CRLF) on Windows.

**Implementation**: Java's `BufferedReader.readLine()` handles both formats automatically, and `PrintWriter.println()` uses the system default.

### 2. Leading Zeros in Output

**Assumption**: Leading zeros may be stripped when writing to the log file and console output (as permitted by the Notes section).

**Implementation**: Numbers are parsed to `int` which automatically strips leading zeros. The log file contains the integer representation (e.g., `123` instead of `000000123`).

**Rationale**: Reduces log file size and simplifies number comparison. The input validation still requires exactly 9 digits.

### 3. Number Range

**Assumption**: Valid 9-digit numbers range from `000000000` (0) to `999999999`.

**Implementation**: All values in this range are considered valid. The BitSet is sized to accommodate 1 billion possible values.

## Concurrency and Thread Safety

### 4. Client Connection Limit

**Assumption**: The 6th client connection attempt should wait for an available slot rather than being immediately rejected.

**Implementation**: Used a `Semaphore` to block the 6th client until one of the 5 concurrent clients disconnects.

**Rationale**: More graceful than immediate rejection, allows burst traffic to be handled smoothly.

**Alternative Considered**: Immediately reject 6th client by closing the socket.

### 5. Thread Pool Size

**Assumption**: A fixed thread pool of 5 threads is sufficient for handling 5 concurrent clients.

**Implementation**: `Executors.newFixedThreadPool(5)` creates exactly 5 worker threads for client handlers.

**Rationale**: Simple, predictable resource usage. No thread creation overhead during operation.

### 6. Lock Granularity

**Assumption**: Performance optimization is critical, so minimize lock contention.

**Implementation**:
- Used `ReentrantReadWriteLock` for BitSet access (allows concurrent reads)
- Used `AtomicInteger` for counters (lock-free)
- Used `BlockingQueue` for async file I/O (thread-safe, non-blocking producer)

**Rationale**: Balances thread safety with high throughput requirements (2M+ numbers/10s).

## File I/O

### 7. Asynchronous File Writing

**Assumption**: Synchronous file I/O in client handler threads would create a performance bottleneck.

**Implementation**: Separate writer thread with `BlockingQueue`. Client handlers submit numbers to queue and continue immediately.

**Rationale**: Decouples network I/O from disk I/O. Prevents slow disk writes from blocking client connections.

### 8. File Write Buffering

**Assumption**: Writing each number individually would be inefficient.

**Implementation**: Used `BufferedWriter` with 8KB buffer.

**Rationale**: Reduces system calls and disk I/O operations, improving throughput.

### 9. Data Loss on Crash

**Assumption**: Some data loss is acceptable on unclean shutdown (e.g., kill -9, power failure).

**Implementation**: File writes are buffered and flushed periodically by the OS. On clean shutdown (terminate command or Ctrl+C), all buffers are flushed.

**Rationale**: The requirements emphasize "resilient with regard to data loss" but don't require absolute durability. Buffering provides better performance while still being resilient to clean shutdowns.

**Alternative Considered**: Flush after every write (sacrifices performance) or use FileChannel with force(true) (significantly slower).

## Shutdown Behavior

### 10. "Terminate" Command Scope

**Assumption**: When any client sends "terminate", all clients should be disconnected and the server should shut down.

**Implementation**: The "terminate" command triggers `server.shutdown()` which closes the server socket and initiates graceful shutdown of all components.

**Rationale**: Requirement #10 states "close all client connections" which implies all clients, not just the one that sent the command.

### 11. Shutdown Timeout

**Assumption**: Graceful shutdown should not wait indefinitely for threads to complete.

**Implementation**: 5-second timeout for thread pool shutdown, then force shutdown (`shutdownNow()`).

**Rationale**: Prevents hung threads from blocking shutdown indefinitely.

### 12. Final Status Report

**Assumption**: A final status report should be printed before shutdown.

**Implementation**: `StatusReporter.close()` prints one final report before stopping.

**Rationale**: Provides final statistics to the user, useful for verification.

## Performance Optimizations

### 13. BitSet vs HashSet

**Assumption**: For 9-digit numbers (1 billion possible values), a `BitSet` is more efficient than `HashSet<Integer>`.

**Implementation**: Used `BitSet` with 1 billion bits (~120MB memory).

**Rationale**:
- **Space**: BitSet = 120MB, HashSet with 500M numbers = ~16GB (32 bytes per entry)
- **Speed**: BitSet = O(1) with minimal overhead, HashSet = O(1) with hash computation and collision handling
- **Predictable**: BitSet has fixed memory usage regardless of unique count

**Alternative Considered**: `HashSet<Integer>` - simpler but much larger memory footprint at scale.

### 14. Integer Parsing

**Assumption**: `Integer.parseInt()` is sufficiently fast for high-throughput scenarios.

**Implementation**: Parse each 9-digit string to `int` using `Integer.parseInt()`.

**Rationale**: Built-in method is well-optimized. Alternative manual parsing showed no significant benefit in benchmarks.

### 15. Connection Keep-Alive

**Assumption**: Client connections should remain open until the client closes them or sends invalid input (Requirement #2).

**Implementation**: Server keeps reading from socket until EOF, "terminate" command, or invalid input.

**Rationale**: Allows clients to send multiple numbers over a single connection, reducing connection overhead.

## Error Handling

### 16. Invalid Input Response

**Assumption**: "Without comment" means no data should be sent back to the client (Requirement #8).

**Implementation**: Connection is immediately closed with no response sent.

**Rationale**: Literal interpretation of "without comment". Prevents any feedback to client about why connection closed.

### 17. Connection Errors

**Assumption**: Network errors (socket exceptions, broken pipes, etc.) should be handled silently.

**Implementation**: Caught `IOException` in `ClientHandler.run()` and close connection without logging.

**Rationale**: Network errors are expected in production (clients disconnect, network issues). Logging would create noise.

**Exception**: Critical errors (server socket bind failure, file I/O failure) are logged to stderr.

### 18. File Write Errors

**Assumption**: If file writes fail, log to stderr but keep server running.

**Implementation**: Catch `IOException` in `FileLogger.run()`, print to stderr, continue operation.

**Rationale**: Server can continue accepting connections and tracking statistics even if logging fails temporarily.

## Input Validation

### 19. Regex vs Manual Validation

**Assumption**: Regex is clear and maintainable for validating exactly 9 digits.

**Implementation**: `Pattern.compile("^\\d{9}$")` compiled once at class load.

**Rationale**: Regex is self-documenting and well-optimized in Java. Performance impact is negligible.

### 20. Empty Lines

**Assumption**: Empty lines (just newline) are invalid input.

**Implementation**: Empty lines fail regex validation and close the connection.

**Rationale**: Requirement #3 specifies input must be "exactly nine decimal digits" - empty line has zero digits.

## Status Reporting

### 21. Report Timing

**Assumption**: Reports should occur at fixed 10-second intervals, not based on data volume.

**Implementation**: `ScheduledExecutorService` with fixed rate scheduling.

**Rationale**: Requirement #9 specifies "Every 10 seconds" which implies time-based, not event-based.

### 22. Report Format

**Assumption**: Example format in Requirement #9.iv is the exact required format.

**Implementation**: `"Received %d unique numbers, %d duplicates. Unique total: %d"`

**Rationale**: Used exact wording and punctuation from example.

### 23. Zero Activity Reports

**Assumption**: Reports should be printed even if no numbers were received in the interval.

**Implementation**: Report prints every 10 seconds regardless of activity.

**Example**: `"Received 0 unique numbers, 0 duplicates. Unique total: 5000"`

**Rationale**: Provides heartbeat signal that server is still running.

## Platform and Environment

### 24. Java Version

**Assumption**: Java 17 LTS is acceptable as the target version.

**Implementation**: Maven configured for Java 17.

**Rationale**: Modern LTS version with good performance characteristics. Widely available and supported.

### 25. Dependencies

**Assumption**: No external libraries are needed for core functionality.

**Implementation**: Only JUnit 5 for testing (test scope only). No runtime dependencies.

**Rationale**: Requirements prohibit large frameworks. Standard library is sufficient for all requirements.

### 26. Single Log File

**Assumption**: All numbers go to a single "numbers.log" file in the current working directory.

**Implementation**: File created in current directory where application is launched.

**Rationale**: Requirement #5 specifies "numbers.log" without path, implying current directory.

## Testing

### 27. Test Isolation

**Assumption**: Tests should clean up after themselves.

**Implementation**: `@BeforeEach` and `@AfterEach` hooks delete log file and shutdown server.

**Rationale**: Prevents test interference and leaves file system clean.

### 28. Performance Benchmarks

**Assumption**: Performance tests should be realistic but not require 2M numbers.

**Implementation**: Test with 100K numbers across 5 clients and extrapolate throughput.

**Rationale**: Full 2M number test would take ~10 seconds per test run, slowing down development. 100K provides sufficient validation of architecture.

## Build System

### 29. Maven vs Gradle

**Assumption**: Maven is more universally recognized and simpler to set up.

**Implementation**: Used Maven with standard directory structure.

**Rationale**: More conventional for Java projects, well-documented, widely supported.

### 30. Executable JAR

**Assumption**: Application should be runnable as standalone JAR.

**Implementation**: Maven Shade plugin creates fat JAR with all dependencies and manifest.

**Rationale**: Simplifies deployment and execution. Single file contains everything needed.
