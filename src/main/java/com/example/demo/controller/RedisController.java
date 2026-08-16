package com.example.demo.controller;

import com.example.demo.service.RedisService;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.Map;

@RestController
public class RedisController {

    public RedisService redisService;

    public RedisController(RedisService redisService) {
        this.redisService = redisService;
    }

    // POST /set
    @PostMapping("/set")
    public void set(@RequestBody Map<String, String> requestBody) throws IOException {
        String key = requestBody.get("key");
        String value = requestBody.get("value");
        String expiresIn = requestBody.get("expires_in");

        redisService.set(key, value, expiresIn);
    }

    // GET /get
    @GetMapping("/get/{key}")
    public String get(@PathVariable String key) throws IOException {
        return redisService.get(key);
    }

    // DELETE /del
    @DeleteMapping("/del/{key}")
    public void del(@PathVariable String key) throws IOException {
        redisService.delete(key);
    }
}