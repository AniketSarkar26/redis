package com.example.demo.tcp;

import com.example.demo.command.CommandRegistry;
import com.example.demo.resp.RespParser;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
public class RedisTcpServer {
    private static final int PORT = 6379;

    private final CommandRegistry commandRegistry;
    private final ExecutorService clientPool = Executors.newCachedThreadPool();

    public RedisTcpServer(CommandRegistry commandRegistry) {
        this.commandRegistry = commandRegistry;
    }

    public void start() throws IOException {
        ServerSocket serverSocket = new ServerSocket(PORT);
        System.out.println("Redis TCP server started on port " + PORT);

        Thread acceptThread = new Thread(() -> acceptLoop(serverSocket), "redis-tcp-acceptor");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    private void acceptLoop(ServerSocket serverSocket) {
        while (true) {
            try {
                Socket clientSocket = serverSocket.accept();
                System.out.println("Client connected: " + clientSocket.getInetAddress());
                clientPool.submit(() -> handleClient(clientSocket));
            } catch (IOException e) {
                System.out.println("Error accepting client connection: " + e.getMessage());
            }
        }
    }

    private void handleClient(Socket clientSocket) {
        try {
            RespParser parser = new RespParser(clientSocket.getInputStream());
            OutputStream outputStream = clientSocket.getOutputStream();

            while (true) {
                List<String> command = parser.parse();

                if (command == null) {
                    break;
                }
                System.out.println("Command received: " + command);

                String response = commandRegistry.execute(command);
                outputStream.write(response.getBytes());
                outputStream.flush();
            }
        } catch (IOException e) {
            System.out.println("Client disconnected");
        } finally {
            try {
                clientSocket.close();
            } catch (IOException ignored) {
            }
        }
    }
}
