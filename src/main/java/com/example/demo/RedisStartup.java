package com.example.demo;

import com.example.demo.service.RedisService;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RedisStartup {
    @Bean
    ApplicationRunner loadAof(RedisService redisService) {
        return args -> {
            redisService.loadFromAof();
        };
    }
}
