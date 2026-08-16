package com.example.demo.service;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RedisService {

    private final ConcurrentHashMap<String,String> map;
    private final ConcurrentHashMap<String,Long> timeToLeave;
    private final AofService aof;

    public RedisService(AofService aof) {
        this.map = new ConcurrentHashMap<>();;
        this.timeToLeave = new ConcurrentHashMap<>();
        this.aof = aof;
    }

    public synchronized void set(String key,String value, String expiresIn) throws IOException {
        long ttl = -1;
        if(expiresIn!=null && !expiresIn.isEmpty()){
            ttl = convert_to_unix(expiresIn);
            timeToLeave.put(key,ttl);
        } else {
            timeToLeave.remove(key);
        }
        aof.append("SET " + key + " " + value + " " + ttl);
        map.put(key,value);
    }

    public String get(String key) throws IOException {
        validate_expiry(key);
        return map.get(key);
    }

    public synchronized void delete(String key) throws IOException {
        aof.append("DEL " + key);
        map.remove(key);
    }

    private void validate_expiry(String key) throws IOException {
        long currentUnixSeconds = Instant.now().getEpochSecond();
        long expiresIn = timeToLeave.get(key);
        if(currentUnixSeconds > expiresIn){
            timeToLeave.remove(key);
            delete(key);
        }
    }

    private long convert_to_unix(String expiresIn){
        String[] unixTime = expiresIn.split("\\.");
        int time = Integer.valueOf(unixTime[0]);
        String duration = unixTime[1];
        long ttl = 0L;

        switch(duration){
            case "seconds":
                ttl = Instant.now().plus(Duration.ofSeconds(time)).getEpochSecond();
                break;
            case "minutes":
                ttl = Instant.now().plus(Duration.ofMinutes(time)).getEpochSecond();
                break;
            case "hours":
                ttl = Instant.now().plus(Duration.ofHours(time)).getEpochSecond();
                break;
            case "days":
                ttl = Instant.now().plus(Duration.ofDays(time)).getEpochSecond();
                break;
            case "weeks":
                ttl = Instant.now().plus(Duration.ofDays(time* 7L)).getEpochSecond();
                break;
            case "months":
                ttl = Instant.now().plus(Duration.ofDays(time* 30L)).getEpochSecond();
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

                map.put(key, value);

                if (ttl != -1) {
                    if (Instant.now().getEpochSecond() < ttl) {
                        timeToLeave.put(key, ttl);
                    } else {
                        map.remove(key);
                    }
                }

            } else if (operation.equals("DEL")) {

                String key = parts[1];

                map.remove(key);
                timeToLeave.remove(key);
            }
        });
    }
}
