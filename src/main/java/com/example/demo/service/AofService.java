package com.example.demo.service;

import org.springframework.stereotype.Service;

import java.io.*;
import java.util.function.Consumer;

@Service
public class AofService {

    private static final String AOF_FILE = "redis.aof";
    private final BufferedWriter writer;

    public AofService() throws IOException {
        writer = new BufferedWriter(new FileWriter(AOF_FILE, true));
    }

    public synchronized void append(String command) throws IOException {
        writer.write(command);
        writer.newLine();
        writer.flush();
    }

    public void load(Consumer<String> commandConsumer) throws IOException {

        File file = new File(AOF_FILE);

        if (!file.exists()) {
            return;
        }

        try (BufferedReader reader = new BufferedReader(
                new FileReader(file))) {

            String command;

            while ((command = reader.readLine()) != null) {
                if (!command.isBlank()) {
                    commandConsumer.accept(command);
                }
            }
        }
    }
}
