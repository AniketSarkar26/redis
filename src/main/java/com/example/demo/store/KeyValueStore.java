package com.example.demo.store;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

public class KeyValueStore {

    private record Entry(String value, Long expiresAtEpochMillis) {
        boolean isExpired() {
            return expiresAtEpochMillis != null && Instant.now().toEpochMilli() >= expiresAtEpochMillis;
        }
    }

    private final ConcurrentHashMap<String, Entry> data = new ConcurrentHashMap<>();

    public void set(String key, String value, Long expiresAtEpochMillis) {
        data.put(key, new Entry(value, expiresAtEpochMillis));
    }

    public String get(String key) {
        Entry entry = data.compute(key, (k, e) -> (e == null || e.isExpired()) ? null : e);
        return entry == null ? null : entry.value();
    }

    public boolean exists(String key) {
        return get(key) != null;
    }

    public boolean delete(String key) {
        return data.remove(key) != null;
    }
}
