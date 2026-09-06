package com.example.demo.service;

import com.example.demo.store.KeyValueStore;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;

@Service
public class RedisService {

    private final KeyValueStore store;
    private final AofService aof;

    public RedisService(AofService aof) {
        this.store = new KeyValueStore();
        this.aof = aof;
    }

    // Used by the REST API, which expresses TTL as "<amount>.<unit>" (e.g. "10.seconds")
    public void set(String key, String value, String expiresIn) throws IOException {
        Long ttl = (expiresIn != null && !expiresIn.isEmpty()) ? convert_to_epoch_millis(expiresIn) : null;
        persistAndStore(key, value, ttl);
    }

    // Used by the RESP SET command, which expresses TTL as an absolute unix-epoch-millisecond value
    public void setWithAbsoluteExpiry(String key, String value, Long expiresAtEpochMillis) throws IOException {
        persistAndStore(key, value, expiresAtEpochMillis);
    }

    private void persistAndStore(String key, String value, Long ttl) throws IOException {
        aof.append("SET " + key + " " + value + " " + (ttl == null ? -1 : ttl));
        store.set(key, value, ttl);
    }

    public String get(String key) {
        return store.get(key);
    }

    public boolean exists(String key) {
        return store.exists(key);
    }

    public boolean delete(String key) throws IOException {
        aof.append("DEL " + key);
        return store.delete(key);
    }

    private long convert_to_epoch_millis(String expiresIn){
        String[] unixTime = expiresIn.split("\\.");
        int time = Integer.valueOf(unixTime[0]);
        String duration = unixTime[1];
        long ttl = 0L;

        switch(duration){
            case "seconds":
                ttl = Instant.now().plus(Duration.ofSeconds(time)).toEpochMilli();
                break;
            case "minutes":
                ttl = Instant.now().plus(Duration.ofMinutes(time)).toEpochMilli();
                break;
            case "hours":
                ttl = Instant.now().plus(Duration.ofHours(time)).toEpochMilli();
                break;
            case "days":
                ttl = Instant.now().plus(Duration.ofDays(time)).toEpochMilli();
                break;
            case "weeks":
                ttl = Instant.now().plus(Duration.ofDays(time* 7L)).toEpochMilli();
                break;
            case "months":
                ttl = Instant.now().plus(Duration.ofDays(time* 30L)).toEpochMilli();
                break;
        }
        return ttl;
    }

    public void loadFromAof() throws IOException {
        aof.load(command -> {

            String[] parts = command.split(" ");

            String operation = parts[0];

            if (operation.equals("SET")) {

                String key = parts[1];
                String value = parts[2];
                long ttl = Long.parseLong(parts[3]);

                store.set(key, value, ttl == -1 ? null : ttl);

            } else if (operation.equals("DEL")) {

                String key = parts[1];
                store.delete(key);
            }
        });
    }
}
