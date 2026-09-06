package com.example.demo.resp;

public class RespEncoder {

    // RESP Simple String
    public static String simpleString(String value) {
        return "+" + value + "\r\n";
    }

    // RESP Error
    public static String error(String message) {
        return "-" + message + "\r\n";
    }

    // RESP Integer
    public static String integer(long value) {
        return ":" + value + "\r\n";
    }

    // RESP Bulk String
    public static String bulkString(String value) {
        if (value == null) {
            return "$-1\r\n";
        }
        return "$" + value.length() + "\r\n"
                + value + "\r\n";
    }

    // RESP Array
    public static String array(String[] values) {

        if (values == null) {
            return "*-1\r\n";
        }
        StringBuilder response = new StringBuilder();
        response.append("*")
                .append(values.length)
                .append("\r\n");

        for (String value : values) {
            response.append(bulkString(value));
        }
        return response.toString();
    }
}
