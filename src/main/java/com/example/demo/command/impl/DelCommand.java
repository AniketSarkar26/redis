package com.example.demo.command.impl;

import com.example.demo.command.Command;
import com.example.demo.resp.RespEncoder;
import com.example.demo.service.RedisService;

import java.io.IOException;
import java.util.List;

public class DelCommand implements Command {

    private final RedisService redisService;

    public DelCommand(RedisService redisService) {
        this.redisService = redisService;
    }

    @Override
    public String execute(List<String> args) {
        if (args.isEmpty()) {
            return RespEncoder.error("ERR wrong number of arguments for 'del' command");
        }

        int deleted = 0;
        try {
            for (String key : args) {
                if (redisService.delete(key)) {
                    deleted++;
                }
            }
        } catch (IOException e) {
            return RespEncoder.error("ERR " + e.getMessage());
        }
        return RespEncoder.integer(deleted);
    }
}
