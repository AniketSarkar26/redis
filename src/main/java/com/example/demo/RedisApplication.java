package com.example.demo;

import com.example.demo.tcp.RedisTcpServer;
import jakarta.annotation.PostConstruct;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.io.IOException;

@SpringBootApplication
public class RedisApplication {

    private final RedisTcpServer redisTcpServer;

    public RedisApplication(RedisTcpServer redisTcpServer) {
        this.redisTcpServer = redisTcpServer;
    }

    @PostConstruct
    public void startTcpServer() throws IOException {
        redisTcpServer.start();
    }

    public static void main(String[] args) {
		SpringApplication.run(RedisApplication.class, args);
	}

}
