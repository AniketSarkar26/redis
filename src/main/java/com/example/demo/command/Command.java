package com.example.demo.command;

import java.util.List;

public interface Command {
    // args excludes the command name itself; returns a fully RESP-encoded reply
    String execute(List<String> args);
}
