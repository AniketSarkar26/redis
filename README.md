# Redis Clone

A lightweight Redis-like in-memory key-value store built with **Java and Spring Boot**.

The project is built from scratch to understand how Redis works internally, including:

* In-memory key-value storage
* REST APIs for `SET`, `GET`, and `DELETE`
* TTL (Time To Live)
* Append Only File (AOF) persistence
* Data recovery when the application restarts

---

## Features

### 1. In-Memory Key-Value Store

Data is stored in memory using Java's `ConcurrentHashMap`.

```text
key -> value
```

Example:

```text
name -> aniket
age  -> 30
```

---

### 2. SET

Store a key-value pair.

```http
POST /set
Content-Type: application/json
```

Request:

```json
{
  "key": "name",
  "value": "aniket"
}
```

The data is stored in memory and the operation is appended to the AOF file.

---

### 3. GET

Retrieve a value by key.

```http
GET /get/{key}
```

Example:

```http
GET /get/name
```

Response:

```text
aniket
```

Before returning the value, the application checks whether the key has expired.

---

### 4. DELETE

Delete a key.

```http
DELETE /del/{key}
```

Example:

```http
DELETE /del/name
```

The key is removed from memory and a `DEL` operation is written to the AOF.

---

# TTL Support

Keys can optionally have an expiration time.

Example:

```json
{
  "key": "session",
  "value": "abc123",
  "expires_in": "3.hours"
}
```

Supported durations:

```text
seconds
minutes
hours
days
weeks
months
```

The expiration time is converted into an absolute Unix timestamp and stored in memory.

```text
timeToLeave

key      -> expiration timestamp
session  -> 1786812345
```

When the key is accessed, its expiration timestamp is checked.

If the key has expired:

```text
GET
 |
 v
Check TTL
 |
 +---- expired ----> delete key
 |
 +---- valid ------> return value
```

---

# AOF Persistence

The project uses an **Append Only File (AOF)** to persist write operations.

Every write operation is appended to:

```text
redis.aof
```

For example:

```text
SET name aniket -1
SET age 30 -1
SET session abc123 1786812345
DEL age
```

The last value in a `SET` command represents the expiration timestamp.

`-1` means that the key has no expiration.

---

## Why AOF?

The in-memory data would normally be lost when the application stops.

For example:

```text
Application
     |
     v
Memory
 name -> aniket
 age  -> 30
```

After a restart, the memory would be empty.

AOF solves this by persisting commands to disk:

```text
Client
  |
  v
Redis
  |
  +------> Memory
  |
  +------> redis.aof
```

---

# Startup Recovery

When the application starts, it reads the AOF file and replays the commands to reconstruct the in-memory state.

```text
Application starts
        |
        v
Read redis.aof
        |
        v
Replay commands
        |
        v
Rebuild in-memory maps
        |
        v
Application ready
```

For example, if the AOF contains:

```text
SET name aniket -1
SET age 30 -1
DEL age
```

The commands are replayed in order:

```text
SET name aniket
        |
        v
name -> aniket

SET age 30
        |
        v
name -> aniket
age  -> 30

DEL age
        |
        v
name -> aniket
```

After startup, the final state is:

```text
name -> aniket
```

---

# Expired Keys During Recovery

TTL information is also stored in the AOF.

For example:

```text
SET session abc123 1786812345
```

During startup, the application checks whether the expiration timestamp is still valid.

```text
                 Read AOF
                    |
                    v
             SET session ...
                    |
                    v
             Check expiration
              /             \
             /               \
          Valid             Expired
            |                  |
            v                  v
      Restore key          Ignore key
      + TTL
```

This prevents expired keys from being restored after a restart.

---

# Architecture

```text
                    HTTP Client
                         |
                         v
                +----------------+
                | RedisController|
                +----------------+
                         |
                         v
                +----------------+
                |  RedisService  |
                +----------------+
                  /            \
                 /              \
                v                v
       +----------------+   +-------------+
       | In-Memory Maps |   | AofService  |
       +----------------+   +-------------+
          |            |           |
          |            |           v
          |            |      redis.aof
          |            |
          v            v
       key/value     TTL
```

### RedisController

Handles HTTP requests:

```text
POST   /set
GET    /get/{key}
DELETE /del/{key}
```

### RedisService

Contains the core Redis logic:

* Store values
* Retrieve values
* Delete values
* Manage TTL
* Check expiration
* Write operations to AOF
* Restore state from AOF

### AofService

Responsible for:

* Appending commands to `redis.aof`
* Reading commands from `redis.aof` during startup

---

# Project Structure

```text
src
└── main
    └── java
        └── com.example.demo
            │
            ├── RedisApplication.java
            │
            ├── controller
            │   └── RedisController.java
            │
            └── service
                ├── RedisService.java
                └── AofService.java

redis.aof
```

---

# API Examples

## SET without TTL

```bash
curl -X POST http://localhost:8080/set \
  -H "Content-Type: application/json" \
  -d '{
    "key": "name",
    "value": "aniket"
  }'
```

AOF:

```text
SET name aniket -1
```

---

## SET with TTL

```bash
curl -X POST http://localhost:8080/set \
  -H "Content-Type: application/json" \
  -d '{
    "key": "session",
    "value": "abc123",
    "expires_in": "3.hours"
  }'
```

AOF:

```text
SET session abc123 <expiration-timestamp>
```

---

## GET

```bash
curl http://localhost:8080/get/session
```

---

## DELETE

```bash
curl -X DELETE http://localhost:8080/del/session
```

AOF:

```text
DEL session
```

---

# Running the Project

### Prerequisites

* Java
* Gradle
* Spring Boot

### Start the application

```bash
./gradlew bootRun
```

Or build and run:

```bash
./gradlew build
java -jar build/libs/*.jar
```

The application will start on:

```text
http://localhost:8080
```

---

# Persistence Flow

The complete write flow is:

```text
                SET request
                     |
                     v
              RedisController
                     |
                     v
               RedisService
                 /       \
                /         \
               v           v
        Calculate TTL    AofService
               |             |
               v             v
        Update memory    Append to disk
```

The recovery flow is:

```text
             Application Start
                    |
                    v
             AofService.load()
                    |
                    v
               Read redis.aof
                    |
                    v
             RedisService
                    |
          +---------+---------+
          |                   |
        SET                   DEL
          |                   |
          v                   v
    Restore memory       Remove from memory
          |
          v
      Check TTL
```

---

# Current AOF Format

The current implementation uses a simple command-based format:

```text
SET <key> <value> <expiration-timestamp>
DEL <key>
```

Examples:

```text
SET name aniket -1
SET age 30 -1
SET session abc123 1786812345
DEL age
```

---

# Design Decisions

### ConcurrentHashMap

The in-memory database uses `ConcurrentHashMap` to provide thread-safe access to stored data.

Two maps are maintained:

```text
map

key -> value
```

and:

```text
timeToLeave

key -> expiration timestamp
```

### Absolute Expiration Timestamp

Instead of storing remaining TTL:

```text
3600 seconds
```

the system stores the expiration time:

```text
currentTime + 3600
```

This makes expiration checks straightforward:

```text
currentTime > expirationTime
```

---

# Limitations

This is an educational Redis implementation and does not currently implement the complete Redis protocol or feature set.

Some areas that can be improved include:

* RESP protocol
* AOF rewrite/compaction
* AOF corruption recovery
* Configurable `fsync` policies
* More Redis commands
* Persistence snapshots
* Replication
* Pub/Sub
* Transactions
* Distributed operation
* Authentication
* Memory eviction policies
* Advanced TTL handling

---

# Future Improvements

Possible next steps:

### 1. AOF Rewrite

The AOF can grow indefinitely.

For example:

```text
SET A 1
SET A 2
SET A 3
SET A 4
```

Only the final state is required:

```text
SET A 4
```

An AOF rewrite can compact the file.

---

### 2. RESP Protocol

Replace the current space-separated format:

```text
SET key value ttl
```

with Redis's RESP protocol.

This would allow values containing spaces and provide a more Redis-compatible protocol.

---

### 3. Configurable Durability

Support different persistence modes:

```text
Always fsync
Every second
OS controlled
```

This provides a trade-off between performance and durability.

---

# Learning Goals

This project is primarily intended to understand the internal concepts behind Redis, including:

* In-memory databases
* Hash-based key-value storage
* TTL and expiration
* Append-only persistence
* Crash recovery
* Command replay
* Disk durability
* Concurrency
* Persistence architecture

---

## License

This project is intended for learning and experimentation.
