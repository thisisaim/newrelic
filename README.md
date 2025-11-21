# Number Server

A high-performance TCP server that accepts 9-digit numbers from up to 5 concurrent clients, de-duplicates them, and logs unique numbers to a file.

## Requirements

- Java 17 or higher
- Maven 3.6 or higher

## Build Instructions

Build the project using Maven:

```bash
mvn clean package
```

This will:
- Compile all source files
- Run all tests
- Create an executable JAR file: `target/number-server.jar`

## Running the Application

### Option 1: Using Maven

```bash
mvn exec:java -Dexec.mainClass="com.newrelic.Application"
```

### Option 2: Using the JAR file

After building, run:

```bash
java -jar target/number-server.jar
```

The server will:
1. Start listening on TCP port **4000**
2. Create/clear the **numbers.log** file
3. Accept connections from up to **5 concurrent clients**
4. Print status reports every **10 seconds**

### Expected Output

```
Number Server listening on port 4000...
Received 50 unique numbers, 2 duplicates. Unique total: 50
Received 120 unique numbers, 5 duplicates. Unique total: 170
Received 0 unique numbers, 0 duplicates. Unique total: 170
```

## Testing the Server

### Automated Tests

Run the comprehensive test suite (9 tests covering all requirements):

```bash
mvn test
```

**Expected output:**
```
Tests run: 9, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

---

### Manual Testing

**IMPORTANT:** First, make sure the server is running in one terminal:
```bash
cd /Users/aim/Documents/new-relic/submission/java
java -jar target/number-server.jar
```

Then use any of the methods below in a **separate terminal**.

---

### Method 1: Interactive Testing with Netcat (Recommended)

**Best for:** Interactive testing where you can type numbers one at a time.

**Step 1:** Open a new terminal and connect:
```bash
nc localhost 4000
```

**Step 2:** Type 9-digit numbers (press Enter after each):
```
123456789
000000001
987654321
123456789
```

**Step 3:** Watch the server terminal - you should see status reports every 10 seconds:
```
Received 3 unique numbers, 1 duplicates. Unique total: 3
```

**Step 4:** Check the log file (in another terminal):
```bash
cat numbers.log
```

You should see:
```
123456789
1
987654321
```
(Note: Duplicates are filtered, leading zeros stripped)

**Step 5:** Stop the server by typing:
```
terminate
```

Then press `Ctrl+C` to exit netcat.

---

### Method 2: Quick Batch Testing with Netcat

**Best for:** Quick one-off tests without interaction.

**Send multiple numbers at once:**
```bash
echo -e "123456789\n000000001\n999999999" | nc localhost 4000
```

**Test duplicate detection:**
```bash
echo -e "111111111\n111111111\n111111111" | nc localhost 4000
```

Then check the log - should only contain `111111111` once:
```bash
cat numbers.log
```

**Test invalid input (connection should close immediately):**
```bash
echo "12345" | nc localhost 4000
```
(Only 5 digits - invalid, connection closes)

**Stop the server:**
```bash
echo "terminate" | nc localhost 4000
```

---

### Method 3: Testing with Telnet (if available)

**Note:** macOS does not include telnet by default. Use Method 1 (netcat) instead.

If you have telnet installed:
```bash
telnet localhost 4000
```

Then type 9-digit numbers as shown in Method 1.

---

### Method 4: Test Multiple Concurrent Clients

**Test the 5-client limit:**

**Step 1:** Open 5 separate terminals and run in each:
```bash
nc localhost 4000
```

**Step 2:** In each terminal, send some numbers:
```
111111111
222222222
```

**Step 3:** Open a 6th terminal and try to connect:
```bash
nc localhost 4000
```

The 6th client will wait until one of the first 5 disconnects.

**Step 4:** Disconnect one client (Ctrl+C in one of the first 5 terminals).

**Step 5:** The 6th client should now connect.

---

### Method 5: Comprehensive Test Script

Create an automated test script:

```bash
cat > comprehensive_test.sh << 'EOF'
#!/bin/bash

echo "=== Testing Number Server ==="

# Test 1: Valid numbers
echo -e "\n1. Sending valid 9-digit numbers..."
echo -e "123456789\n000000001\n999999999" | nc localhost 4000

# Test 2: Duplicates
echo -e "\n2. Testing duplicate detection..."
echo -e "555555555\n555555555\n555555555" | nc localhost 4000

# Test 3: More unique numbers
echo -e "\n3. Sending more unique numbers..."
echo -e "111111111\n222222222\n333333333" | nc localhost 4000

# Wait for file to be written
sleep 2

# Check log file
echo -e "\n4. Checking numbers.log..."
echo "=== Contents of numbers.log ==="
cat numbers.log
echo "=== End of log ==="

# Count unique numbers
echo -e "\n5. Total unique numbers logged:"
wc -l < numbers.log

echo -e "\nTest complete! Server should show these in status reports."
EOF

chmod +x comprehensive_test.sh
./comprehensive_test.sh
```

---

### Method 6: Performance Test

Send a large batch of numbers to test throughput:

```bash
# Generate 10,000 unique numbers and send to server
for i in {1..10000}; do
  printf "%09d\n" $i
done | nc localhost 4000
```

Watch the server terminal - it should handle this quickly and report stats in the next status update.

---

## Verifying Test Results

### Check Server Console Output

In the terminal where the server is running, you should see:

1. **Startup message:**
   ```
   Number Server listening on port 4000...
   ```

2. **Status reports every 10 seconds:**
   ```
   Received 50 unique numbers, 2 duplicates. Unique total: 50
   Received 120 unique numbers, 5 duplicates. Unique total: 170
   ```

3. **Shutdown message when terminated:**
   ```
   Shutdown initiated...
   Received 0 unique numbers, 0 duplicates. Unique total: 170
   Shutdown complete.
   ```

### Check numbers.log File

```bash
cat numbers.log
```

**Verify:**
- Only unique numbers appear (no duplicates)
- One number per line
- Leading zeros are stripped (e.g., `000000001` becomes `1`)
- File is cleared when server restarts

### Count Total Unique Numbers

```bash
wc -l < numbers.log
```

This should match the "Unique total" shown in the server's last status report.

---

## Testing Checklist

Use this checklist to verify all functionality:

- [ ] Server starts - Shows "Number Server listening on port 4000..."
- [ ] Accepts valid 9-digit numbers - Numbers appear in numbers.log
- [ ] Rejects invalid input - Connection closes immediately for "12345"
- [ ] Filters duplicates - Same number sent twice only appears once in log
- [ ] Status reports work - Prints stats every 10 seconds
- [ ] Handles leading zeros - "000000001" is accepted and logged as "1"
- [ ] Terminate command works - Server shuts down cleanly
- [ ] Multiple clients work - Can connect 5 clients simultaneously
- [ ] 6th client waits - 6th connection attempt queues until slot opens
- [ ] Log file clears on restart - numbers.log is empty when server starts

---

## Quick Test Commands Reference

```bash
# Start server
java -jar target/number-server.jar

# Connect interactively (in new terminal)
nc localhost 4000

# Send batch of numbers
echo -e "123456789\n000000001\n999999999" | nc localhost 4000

# Test invalid input
echo "12345" | nc localhost 4000

# Stop server
echo "terminate" | nc localhost 4000

# View log file
cat numbers.log

# Count unique numbers
wc -l < numbers.log

# Run automated tests
mvn test
```

## Input Format

### Valid Input

- Exactly **9 decimal digits** (0-9)
- Must include leading zeros if needed
- Followed by newline

Examples of valid input:
- `123456789`
- `000000001`
- `007007009`

### Special Commands

- `terminate` - Shuts down the server gracefully and closes all client connections

### Invalid Input

Any input that doesn't match the format above will cause the connection to close immediately.

Examples of invalid input:
- `12345` (too short)
- `1234567890` (too long)
- `abc123456` (contains letters)
- `123 456 789` (contains spaces)

## Output Files

### numbers.log

Contains all unique numbers received, one per line:
- Only unique numbers (no duplicates)
- Numbers may have leading zeros stripped
- Created/cleared when server starts
- Written in real-time as numbers are received

## Server Behavior

1. **Port**: Listens on TCP port 4000
2. **Concurrent Clients**: Maximum 5 simultaneous connections
3. **Client Limit**: 6th connection attempt will wait until a slot opens
4. **Duplicate Detection**: Uses in-memory BitSet for O(1) lookup
5. **Invalid Input**: Connection closed immediately without response
6. **Terminate Command**: Shuts down server and all client connections
7. **Status Reports**: Printed every 10 seconds showing:
   - Unique numbers received since last report
   - Duplicate numbers received since last report
   - Total unique numbers received

## Performance

The server is optimized for high throughput:

- **Target**: 2,000,000+ numbers per 10-second period
- **Architecture**: Asynchronous file I/O, lock-free counters
- **Memory**: ~120MB for BitSet (tracks all 1 billion possible values)
- **Concurrency**: Fixed thread pool with minimal lock contention

## Stopping the Server

### Graceful Shutdown

Send the `terminate` command from any connected client:

```bash
echo "terminate" | nc localhost 4000
```

### Force Stop

Press `Ctrl+C` in the terminal running the server.

## Project Structure

```
src/
├── main/java/com/newrelic/
│   ├── Application.java       - Entry point
│   ├── NumberServer.java      - Main server orchestrator
│   ├── ClientHandler.java     - Handles individual client connections
│   ├── NumberRegistry.java    - Thread-safe duplicate detection
│   ├── FileLogger.java        - Asynchronous file writing
│   └── StatusReporter.java    - Periodic status reporting
└── test/java/com/newrelic/
    └── NumberServerTest.java  - Comprehensive test suite
```

## Troubleshooting

### Port Already in Use

If you see `Address already in use`:
- Another instance is already running
- Another application is using port 4000
- Wait a few seconds for the OS to release the port

### Log File Permissions

The server needs write permissions in the current directory to create `numbers.log`.

### Connection Refused

Make sure the server is running and listening on port 4000.

## Architecture Highlights

- **BitSet-based deduplication**: O(1) lookup for 1 billion possible 9-digit numbers
- **Async file I/O**: BlockingQueue decouples client handlers from disk writes
- **Thread pool**: Fixed pool prevents thread explosion under load
- **Read-write locks**: Concurrent reads with exclusive writes to BitSet
- **Atomic counters**: Lock-free statistics tracking
