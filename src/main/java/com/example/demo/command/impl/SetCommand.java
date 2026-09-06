package com.example.demo.command.impl;

import com.example.demo.command.Command;
import com.example.demo.resp.RespEncoder;
import com.example.demo.service.RedisService;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

// SET key value [EX seconds | PX milliseconds]
public class SetCommand implements Command {

    private final RedisService redisService;

    public SetCommand(RedisService redisService) {
        this.redisService = redisService;
    }

    @Override
    public String execute(List<String> args) {
        if (args.size() < 2) {
            return RespEncoder.error("ERR wrong number of arguments for 'set' command");
        }

        String key = args.get(0);
        String value = args.get(1);
        Long expiresAt = null;

        if (args.size() > 2) {
            if (args.size() != 4) {
                return RespEncoder.error("ERR syntax error");
            }

            long amount;
            try {
                amount = Long.parseLong(args.get(3));
            } catch (NumberFormatException e) {
                return RespEncoder.error("ERR value is not an integer or out of range");
            }

            switch (args.get(2).toUpperCase()) {
                case "EX" -> expiresAt = Instant.now().toEpochMilli() + (amount * 1000);
                case "PX" -> expiresAt = Instant.now().toEpochMilli() + amount;
                default -> {
                    return RespEncoder.error("ERR syntax error");
                }
            }
        }

        try {
            redisService.setWithAbsoluteExpiry(key, value, expiresAt);
        } catch (IOException e) {
            return RespEncoder.error("ERR " + e.getMessage());
        }
        return RespEncoder.simpleString("OK");
    }
}
