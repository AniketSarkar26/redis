package com.example.demo.command;

import com.example.demo.command.impl.DelCommand;
import com.example.demo.command.impl.GetCommand;
import com.example.demo.command.impl.PingCommand;
import com.example.demo.command.impl.SetCommand;
import com.example.demo.resp.RespEncoder;
import com.example.demo.service.RedisService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class CommandRegistry {

    private final Map<String, Command> commands;

    public CommandRegistry(RedisService redisService) {
        commands = Map.of(
                "PING", new PingCommand(),
                "GET", new GetCommand(redisService),
                "SET", new SetCommand(redisService),
                "DEL", new DelCommand(redisService)
        );
    }

    public String execute(List<String> commandLine) {
        if (commandLine == null || commandLine.isEmpty()) {
            return RespEncoder.error("ERR empty command");
        }

        String name = commandLine.get(0).toUpperCase();
        Command command = commands.get(name);
        if (command == null) {
            return RespEncoder.error("ERR unknown command '" + name + "'");
        }

        return command.execute(commandLine.subList(1, commandLine.size()));
    }
}
