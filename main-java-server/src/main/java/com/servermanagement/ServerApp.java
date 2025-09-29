package com.servermanagement;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;

public class ServerApp {
    private static final int PORT = 5000;
    private static final String NODE_SERVER = "http://localhost:8080";

    public static void main(String[] args) {
        ExecutorService pool = Executors.newCachedThreadPool();

        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            System.out.println("✅ Main Java Server started on port " + PORT);

            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("🔗 Client connected: " + clientSocket.getRemoteSocketAddress());
                pool.execute(new ClientHandler(clientSocket));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    static class ClientHandler implements Runnable {
        private final Socket clientSocket;

        ClientHandler(Socket socket) {
            this.clientSocket = socket;
        }

        @Override
        public void run() {
            try (BufferedReader in = new BufferedReader(
                         new InputStreamReader(clientSocket.getInputStream()));
                 PrintWriter out = new PrintWriter(clientSocket.getOutputStream(), true)) {

                String line;
                while ((line = in.readLine()) != null) {
                    System.out.println("📩 Received from client: " + line);

                    // --- Parse JSON manually ---
                    String clientName = extractValue(line, "client");
                    double cpu = Double.parseDouble(extractValue(line, "cpu"));
                    int memPercent = Integer.parseInt(extractValue(line, "memPercent"));

                    // --- Threshold checks ---
                    if (cpu > 80.0) {
                        String alert = "⚠️ CPU usage high (" + String.format("%.2f", cpu) + "%) on " + clientName;
                        out.println(alert); // send back to client
                        System.out.println("🔔 Sent ALERT: " + alert);
                    }

                    if (memPercent > 40) {
                        String alert = "⚠️ Memory usage high (" + memPercent + "%) on " + clientName;
                        out.println(alert); // send back to client
                        System.out.println("🔔 Sent ALERT: " + alert);
                    }

                    // --- Forward to Node.js dashboard ---
                    forwardToNode(line);
                }

                System.out.println("❌ Client disconnected");

            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        private String extractValue(String json, String key) {
            try {
                String search = "\"" + key + "\":";
                int start = json.indexOf(search);
                if (start == -1) return "";
                start += search.length();

                if (json.charAt(start) == '\"') {
                    int end = json.indexOf("\"", start + 1);
                    return json.substring(start + 1, end);
                } else {
                    int end = json.indexOf(",", start);
                    if (end == -1) end = json.indexOf("}", start);
                    return json.substring(start, end).trim();
                }
            } catch (Exception e) {
                return "";
            }
        }

        private void forwardToNode(String json) {
            try {
                URL url = new URL(NODE_SERVER + "/data");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setDoOutput(true);

                try (OutputStream os = conn.getOutputStream()) {
                    os.write(json.getBytes("UTF-8"));
                    os.flush();
                }

                int responseCode = conn.getResponseCode();
                if (responseCode == 200) {
                    System.out.println("✅ Forwarded to Node.js Dashboard: " + json);
                } else {
                    System.out.println("❌ Failed to forward, HTTP " + responseCode);
                }
                conn.disconnect();
            } catch (Exception e) {
                System.out.println("❌ Error forwarding to Node.js: " + e.getMessage());
            }
        }
    }
}