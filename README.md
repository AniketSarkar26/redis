# Redis Clone

A lightweight Redis-like in-memory key-value store built with **Java and Spring Boot**.

The project is built from scratch to understand how Redis works internally, including:

* In-memory key-value storage
* The RESP protocol over raw TCP, spoken by real Redis clients
* A REST API for `SET`, `GET`, and `DELETE`
* A `Command` abstraction and command registry (like Redis's own command dispatch)
* TTL (Time To Live), with millisecond precision
* Append Only File (AOF) persistence
* Data recovery when the application restarts
* Concurrent handling of multiple clients

## Demo

[![Redis Clone demo video](brag-output/brag.jpg)](https://raw.githubusercontent.com/AniketSarkar26/redis/main/brag-output/brag.mp4)

*Click the image to watch the demo video ([brag.mp4](https://raw.githubusercontent.com/AniketSarkar26/redis/main/brag-output/brag.mp4)).*

---

## Two ways in

The store is reachable two ways, both backed by the same in-memory data:

```text
                     +----------------+
  TCP / RESP  ------>|                |
  (port 6379)        |   RedisService |------> KeyValueStore
                      |                |------> AofService (redis.aof)
  HTTP / JSON ------->|                |
  (port 8080)         +----------------+
```

* **TCP on port 6379** speaks the real [RESP protocol](https://redis.io/docs/latest/develop/reference/protocol-spec/), the same wire format `redis-cli` and every Redis client library use.
* **HTTP on port 8080** is the original REST API from the first phase of the project, kept for convenience (`curl`-friendly, no RESP client needed).

---

## Features

### 1. In-Memory Key-Value Store

Data is stored in memory in a single `ConcurrentHashMap`, keyed by the string key, where each entry holds both the value and its (optional) expiration:

```text
key -> (value, expiresAtEpochMillis)
```

Example:

```text
name -> ("aniket", null)
session -> ("abc123", 1788600000000)
```

Keeping the value and its expiry in one entry (instead of two separate maps) means every operation is a single atomic map access — see [Design Decisions](#design-decisions).

---

### 2. RESP / TCP commands

Connect with any RESP client (`redis-cli`, or raw `nc`/socket code) on port `6379`.

#### PING

```text
> PING
PONG
```

#### SET

```text
SET key value [EX seconds | PX milliseconds]
```

```text
> SET name aniket
OK
> SET session abc123 EX 3600
OK
> SET session abc123 PX 500
OK
```

#### GET

```text
> GET name
"aniket"
> GET missing
(nil)
```

#### DEL

```text
> DEL name session missing
(integer) 2
```

Returns the number of keys that actually existed and were removed.

Unknown commands and malformed arguments get a RESP error reply, e.g.:

```text
> FOOBAR
(error) ERR unknown command 'FOOBAR'
> SET onlykey
(error) ERR wrong number of arguments for 'set' command
```

---

### 3. REST API

#### SET

```http
POST /set
Content-Type: application/json
```

```json
{
  "key": "name",
  "value": "aniket"
}
```

The data is stored in memory and the operation is appended to the AOF file.

#### GET

```http
GET /get/{key}
```

```http
GET /get/name
```

```text
aniket
```

Before returning the value, the application checks whether the key has expired.

#### DELETE

```http
DELETE /del/{key}
```

```http
DELETE /del/name
```

The key is removed from memory and a `DEL` operation is written to the AOF.

---

# TTL Support

Keys can optionally have an expiration.

**Via RESP**, using `EX` (seconds) or `PX` (milliseconds):

```text
SET session abc123 EX 3600
SET session abc123 PX 500
```

**Via REST**, using a `"<amount>.<unit>"` string:

```json
{
  "key": "session",
  "value": "abc123",
  "expires_in": "3.hours"
}
```

Supported units:

```text
seconds
minutes
hours
days
weeks
months
```

Both paths converge on the same internal representation: an **absolute Unix timestamp in milliseconds**, computed once at write time and stored alongside the value.

```text
key      -> expiresAtEpochMillis
session  -> 1788600000000
```

Storing an absolute deadline (rather than a remaining duration) keeps expiration checks a simple comparison, and storing it in **milliseconds** (rather than seconds) is what makes sub-second TTLs like `PX 500` actually work — truncating to whole seconds would make anything under 1000ms expire immediately.

When the key is accessed, its expiration timestamp is checked lazily:

```text
GET
 |
 v
Check expiry
 |
 +---- expired ----> remove key, return nil
 |
 +---- valid ------> return value
```

This check-and-remove happens atomically per key (see [Design Decisions](#design-decisions)), so concurrent readers of an expiring key can't observe a half-expired state.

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
SET session abc123 1788600000000
DEL age
```

The last value in a `SET` command represents the expiration timestamp **in epoch milliseconds**.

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
Rebuild in-memory store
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
SET session abc123 1788600000000
```

During startup, the application checks whether the expiration timestamp is still in the future.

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
   RESP / TCP Client                     HTTP Client
   (redis-cli, sockets)                  (curl, Postman)
          |                                    |
          v                                    v
 +-------------------+               +-------------------+
 |  RedisTcpServer    |               |  RedisController  |
 |  (RespParser/      |               +-------------------+
 |   RespEncoder)     |                         |
 +-------------------+                         |
          |                                    |
          v                                    |
 +-------------------+                         |
 |  CommandRegistry   |                         |
 +-------------------+                         |
          |                                    |
          v                                    v
                  +----------------+
                  |  RedisService  |
                  +----------------+
                    /            \
                   /              \
                  v                v
        +----------------+   +-------------+
        |  KeyValueStore |   | AofService  |
        +----------------+   +-------------+
                                    |
                                    v
                               redis.aof
```

### RedisTcpServer

Owns the raw socket layer:

* Accepts connections on port `6379` on a dedicated background thread (so it never blocks Spring Boot's own startup)
* Hands each client connection to a thread pool, so multiple clients are served concurrently
* Uses `RespParser` to decode incoming RESP arrays into `List<String>` commands, and hands the raw reply string from `CommandRegistry` straight back over the socket

### RespParser / RespEncoder

The wire format layer:

* `RespParser` reads a RESP array of bulk strings off the socket — the format every real Redis client sends a command as
* `RespEncoder` produces each RESP reply type (`+simple`, `-error`, `:integer`, `$bulk`, `*array`)

### Command / CommandRegistry

The dispatch layer, mirroring how Redis itself routes commands:

* `Command` is a one-method interface: given the arguments after the command name, produce a RESP-encoded reply
* Each command (`PingCommand`, `GetCommand`, `SetCommand`, `DelCommand`) is its own class under `command/impl`
* `CommandRegistry` maps the uppercased command name to its `Command` implementation and replies with a RESP error for anything unrecognized

Adding a new Redis command means adding one class and one registry entry — nothing else in the TCP layer changes.

### RedisController

Handles HTTP requests, the other entry point into the same store:

```text
POST   /set
GET    /get/{key}
DELETE /del/{key}
```

### RedisService

The orchestration layer shared by both entry points:

* Translates each protocol's own TTL format (RESP's `EX`/`PX`, REST's `"<amount>.<unit>"`) into one internal representation (absolute epoch-millis)
* Writes every mutation to the AOF before applying it
* Restores state from the AOF on startup

### KeyValueStore

The actual storage engine — deliberately kept free of AOF/TTL-format/protocol concerns:

* A single `ConcurrentHashMap<String, Entry>`, where `Entry` bundles a value with its (nullable) absolute expiry
* `get`/`delete`/`exists` are single atomic map operations; expired entries are evicted lazily on access via `computeIfPresent`-style logic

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
            ├── RedisStartup.java
            │
            ├── controller
            │   └── RedisController.java
            │
            ├── tcp
            │   └── RedisTcpServer.java
            │
            ├── resp
            │   ├── RespParser.java
            │   └── RespEncoder.java
            │
            ├── command
            │   ├── Command.java
            │   ├── CommandRegistry.java
            │   └── impl
            │       ├── PingCommand.java
            │       ├── GetCommand.java
            │       ├── SetCommand.java
            │       └── DelCommand.java
            │
            ├── store
            │   └── KeyValueStore.java
            │
            └── service
                ├── RedisService.java
                └── AofService.java

redis.aof
```

---

# API Examples

## RESP (TCP, port 6379)

Using `redis-cli` (or any RESP client):

```bash
redis-cli -p 6379 PING
redis-cli -p 6379 SET name aniket
redis-cli -p 6379 SET session abc123 EX 3600
redis-cli -p 6379 GET name
redis-cli -p 6379 DEL name
```

## REST (HTTP, port 8080)

### SET without TTL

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

### SET with TTL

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
SET session abc123 <expiration-timestamp-millis>
```

### GET

```bash
curl http://localhost:8080/get/session
```

### DELETE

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

* Java 17+
* Gradle

### Start the application

```bash
./gradlew bootRun
```

Or build and run:

```bash
./gradlew build
java -jar build/libs/*.jar
```

The application exposes:

```text
TCP / RESP  -> localhost:6379   (redis-cli or any Redis client library)
HTTP / REST -> localhost:8080   (curl, Postman, browser)
```

---

# Persistence Flow

The complete write flow, from either entry point, funnels through the same service:

```text
   RESP command                    HTTP request
        |                                |
        v                                v
CommandRegistry                  RedisController
        |                                |
        +----------------+---------------+
                          |
                          v
                    RedisService
                     /        \
                    /          \
                   v            v
          Compute TTL       AofService
            (epoch ms)          |
                   |             v
                   v        Append to disk
             KeyValueStore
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
    Restore into          Remove from
    KeyValueStore          KeyValueStore
          |
          v
      Check TTL
      (skip if already expired)
```

---

# Current AOF Format

The current implementation uses a simple command-based format:

```text
SET <key> <value> <expiration-timestamp-millis>
DEL <key>
```

Examples:

```text
SET name aniket -1
SET age 30 -1
SET session abc123 1788600000000
DEL age
```

---

# Design Decisions

### One entry per key, not two parallel maps

An earlier version of this project kept the value and its TTL in two separate `ConcurrentHashMap`s (`map` and `timeToLeave`). That's a trap: a `GET` on a key that was never given a TTL had to special-case a missing entry in the second map, and it's easy for the two maps to drift out of sync under concurrent writes. `KeyValueStore` now keeps one map of `key -> Entry(value, expiresAt)`, so every read, write, or delete is a single atomic operation on one map — there's no second map that can fall out of sync, and no null-TTL case to special-case.

### Absolute expiration timestamp, in milliseconds

Instead of storing remaining TTL:

```text
3600 seconds
```

the system stores the deadline itself:

```text
currentTimeMillis + 3600_000
```

which makes the expiry check a plain comparison:

```text
currentTimeMillis >= expiresAtEpochMillis
```

It's stored in **milliseconds**, not seconds — a `PX 500` (500ms) TTL would round down to `+0` seconds and expire immediately if the deadline were tracked at second resolution.

### Command pattern for dispatch

Each RESP command is its own class implementing a single-method `Command` interface, looked up by name in `CommandRegistry`. This mirrors how Redis itself dispatches commands, and means new commands don't require touching the TCP/parsing layer at all.

### Thread-per-client concurrency

`RedisTcpServer` accepts connections on a dedicated background thread and hands each client socket to a cached thread pool, so multiple RESP clients are served in parallel. Because `KeyValueStore`'s operations are already atomic per key via `ConcurrentHashMap`, no additional locking is needed at the storage layer for this to be safe.

---

# Limitations

This is an educational Redis implementation and does not currently implement the complete Redis protocol or feature set.

Some areas that can be improved include:

* Full RESP type support in the parser (currently only decodes RESP arrays of bulk strings — which is what real clients send, but the parser doesn't handle other input encodings)
* AOF rewrite/compaction
* AOF corruption recovery
* Configurable `fsync` policies
* More Redis commands (`EXISTS`, `EXPIRE`, `INCR`, `TTL`, data structures beyond strings, ...)
* Persistence snapshots (RDB-style)
* Replication
* Pub/Sub
* Transactions
* Distributed operation
* Authentication
* Memory eviction policies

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

### 2. More commands

`EXISTS`, `EXPIRE`/`TTL`, `INCR`/`DECR`, and beyond-string data structures (lists, hashes, sets) would each slot in as a new `Command` implementation plus one registry entry.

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
* The RESP wire protocol
* Command dispatch (the Command pattern, as Redis itself uses it)
* TTL and expiration, at millisecond precision
* Append-only persistence
* Crash recovery
* Command replay
* Disk durability
* Concurrency (thread-per-client TCP servers, atomic per-key storage)
* Persistence architecture

---

## License

This project is intended for learning and experimentation.
