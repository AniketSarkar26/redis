package com.example.demo.command.impl;

import com.example.demo.command.Command;
import com.example.demo.resp.RespEncoder;

import java.util.List;

public class PingCommand implements Command {

    @Override
    public String execute(List<String> args) {
        if (args.isEmpty()) {
            return RespEncoder.simpleString("PONG");
        }
        return RespEncoder.bulkString(args.get(0));
    }
}
