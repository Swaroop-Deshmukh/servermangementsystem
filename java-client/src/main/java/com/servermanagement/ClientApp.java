package com.servermanagement;

import java.io.*;
import java.net.Socket;
import java.awt.*; 
import java.awt.TrayIcon.MessageType;

import oshi.SystemInfo;
import oshi.hardware.CentralProcessor;
import oshi.hardware.GlobalMemory;

public class ClientApp {
    // 🔔 Popup Notification
    public static void showNotification(String title, String message) {
        if (SystemTray.isSupported()) {
            try {
                SystemTray tray = SystemTray.getSystemTray();
                Image image = Toolkit.getDefaultToolkit().createImage("icon.png"); 
                TrayIcon trayIcon = new TrayIcon(image, "Server Alert");
                trayIcon.setImageAutoSize(true);
                trayIcon.setToolTip("System Alert");
                tray.add(trayIcon);

                trayIcon.displayMessage(title, message, MessageType.WARNING);

                // Remove after showing (avoid stacking icons)
                tray.remove(trayIcon);
            } catch (Exception e) {
                System.out.println("Tray notification failed: " + e.getMessage());
            }
        } else {
            System.out.println("⚠️ System tray not supported, alert: " + message);
        }
    }

    public static void main(String[] args) {
        // 🖥️ Change this to server's IP (not localhost when using multiple laptops!)
        String serverHost = "10.171.43.134";
        int serverPort = 5000;

        SystemInfo si = new SystemInfo();
        CentralProcessor processor = si.getHardware().getProcessor();
        GlobalMemory memory = si.getHardware().getMemory();

        try (Socket socket = new Socket(serverHost, serverPort);
             OutputStream output = socket.getOutputStream();
             PrintWriter writer = new PrintWriter(output, true)) {

            System.out.println("✅ Connected to ServerApp at " + serverHost + ":" + serverPort);

            // Listen for server alerts (in another thread)
            new Thread(() -> {
                try {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                    String response;
                    while ((response = reader.readLine()) != null) {
                        System.out.println("⚠️ ALERT from Server: " + response);
                        showNotification("System Alert", response);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }).start();

            long[] prevTicks = processor.getSystemCpuLoadTicks();
            long startTime = System.currentTimeMillis();

            // Keep sending metrics
            while (true) {
                Thread.sleep(2000); // every 2s

                // --- CPU ---
                long[] ticks = processor.getSystemCpuLoadTicks();
                double cpuLoad = processor.getSystemCpuLoadBetweenTicks(prevTicks) * 100; // %
                prevTicks = ticks;

                // --- Memory ---
                long totalMem = memory.getTotal() / (1024 * 1024); // MB
                long usedMem = (memory.getTotal() - memory.getAvailable()) / (1024 * 1024); // MB
                long memPercent = (usedMem * 100) / totalMem;

                // --- Uptime ---
                long uptimeSeconds = (System.currentTimeMillis() - startTime) / 1000;

                // --- JSON payload ---
                String json = String.format(
                    "{ \"client\": \"%s\", \"cpu\": %.2f, \"memUsed\": %d, \"memTotal\": %d, \"memPercent\": %d, \"uptime\": %d }",
                    java.net.InetAddress.getLocalHost().getHostName(), // 👈 client name = laptop hostname
                    cpuLoad, usedMem, totalMem, memPercent, uptimeSeconds
                );

                // Send to ServerApp
                writer.println(json);
                System.out.println("📤 Sent metrics to ServerApp: " + json);
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}