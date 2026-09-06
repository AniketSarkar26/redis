package com.example.demo.resp;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

public class RespParser {

    private final BufferedReader reader;

    public RespParser(InputStream inputStream) {
        this.reader = new BufferedReader(new InputStreamReader(inputStream));
    }

    public List<String> parse() throws IOException {
        String line = reader.readLine();
        if (line == null) {
            return null;
        }
        // RESP Array
        if (line.startsWith("*")) {
            int numberOfElements = Integer.parseInt(line.substring(1));

            List<String> command = new ArrayList<>();

            for (int i = 0; i < numberOfElements; i++) {
                // Read $<length>
                String lengthLine = reader.readLine();
                if (!lengthLine.startsWith("$")) {
                    throw new IOException("Invalid RESP format");
                }
                int length = Integer.parseInt(lengthLine.substring(1));
                // Read actual value
                String value = reader.readLine();

                if (value == null) {
                    throw new IOException("Unexpected end of input");
                }

                if (value.length() != length) {
                    throw new IOException("Invalid RESP bulk string length");
                }
                command.add(value);
            }
            return command;
        }
        throw new IOException("Unsupported RESP type: " + line);
    }
}