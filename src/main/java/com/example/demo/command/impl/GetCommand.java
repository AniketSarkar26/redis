package com.example.demo.command.impl;

import com.example.demo.command.Command;
import com.example.demo.resp.RespEncoder;
import com.example.demo.service.RedisService;

import java.util.List;

public class GetCommand implements Command {

    private final RedisService redisService;

    public GetCommand(RedisService redisService) {
        this.redisService = redisService;
    }

    @Override
    public String execute(List<String> args) {
        if (args.size() != 1) {
            return RespEncoder.error("ERR wrong number of arguments for 'get' command");
        }
        return RespEncoder.bulkString(redisService.get(args.get(0)));
    }
}
