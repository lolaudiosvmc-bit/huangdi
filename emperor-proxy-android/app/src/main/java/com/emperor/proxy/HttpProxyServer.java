package com.emperor.proxy;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class HttpProxyServer {
    private final int port;
    private ServerSocket serverSocket;
    private volatile boolean running = false;
    private ExecutorService executor;

    public HttpProxyServer(int port) {
        this.port = port;
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket(port);
        running = true;
        executor = Executors.newCachedThreadPool();

        Thread acceptThread = new Thread(() -> {
            while (running && !serverSocket.isClosed()) {
                try {
                    Socket clientSocket = serverSocket.accept();
                    executor.execute(() -> handleClient(clientSocket));
                } catch (IOException e) {
                    if (running) {
                        e.printStackTrace();
                    }
                }
            }
        });
        acceptThread.start();
    }

    public void stop() {
        running = false;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
        }
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    private void handleClient(Socket clientSocket) {
        try (Socket client = clientSocket) {
            client.setSoTimeout(30000);
            InputStream clientIn = new BufferedInputStream(client.getInputStream());
            OutputStream clientOut = client.getOutputStream();

            String requestLine = readLine(clientIn);
            if (requestLine == null || requestLine.isEmpty()) {
                return;
            }

            String[] parts = requestLine.split(" ");
            if (parts.length < 3) {
                return;
            }

            String method = parts[0];
            String target = parts[1];
            String version = parts[2];

            // Read all headers
            StringBuilder headers = new StringBuilder();
            String hostHeader = null;
            String line;
            while ((line = readLine(clientIn)) != null && !line.isEmpty()) {
                if (line.toLowerCase().startsWith("host:")) {
                    hostHeader = line.substring(5).trim();
                }
                if (!line.toLowerCase().startsWith("proxy-connection:")) {
                    headers.append(line).append("\r\n");
                }
            }

            if ("CONNECT".equalsIgnoreCase(method)) {
                handleHttpsTunnel(target, clientIn, clientOut);
            } else {
                handleHttpRequest(method, target, version, headers.toString(), hostHeader, clientIn, clientOut);
            }
        } catch (Exception ignored) {
        }
    }

    private void handleHttpsTunnel(String target, InputStream clientIn, OutputStream clientOut) throws IOException {
        String host;
        int targetPort = 443;
        int colonIdx = target.lastIndexOf(':');
        if (colonIdx != -1) {
            host = target.substring(0, colonIdx);
            targetPort = Integer.parseInt(target.substring(colonIdx + 1));
        } else {
            host = target;
        }

        try (Socket remote = new Socket(host, targetPort)) {
            remote.setSoTimeout(30000);
            clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            clientOut.flush();

            Thread t1 = new Thread(() -> pipe(clientIn, getOut(remote)));
            Thread t2 = new Thread(() -> pipe(getIn(remote), clientOut));
            t1.start();
            t2.start();
            try {
                t1.join();
                t2.join();
            } catch (InterruptedException ignored) {
            }
        }
    }

    private void handleHttpRequest(String method, String target, String version, String headers,
                                   String hostHeader, InputStream clientIn, OutputStream clientOut) throws IOException {
        String host = null;
        int targetPort = 80;
        String path = target;

        if (target.startsWith("http://") || target.startsWith("https://")) {
            URI uri = URI.create(target);
            host = uri.getHost();
            targetPort = uri.getPort() != -1 ? uri.getPort() : 80;
            path = uri.getRawPath();
            if (path == null || path.isEmpty()) path = "/";
            if (uri.getRawQuery() != null) path += "?" + uri.getRawQuery();
        } else if (hostHeader != null) {
            int colonIdx = hostHeader.lastIndexOf(':');
            if (colonIdx != -1) {
                host = hostHeader.substring(0, colonIdx);
                targetPort = Integer.parseInt(hostHeader.substring(colonIdx + 1));
            } else {
                host = hostHeader;
            }
        }

        if (host == null) return;

        try (Socket remote = new Socket(host, targetPort)) {
            remote.setSoTimeout(30000);
            OutputStream remoteOut = remote.getOutputStream();
            InputStream remoteIn = remote.getInputStream();

            String forwardReq = method + " " + path + " " + version + "\r\n"
                    + headers
                    + "Connection: close\r\n\r\n";
            remoteOut.write(forwardReq.getBytes(StandardCharsets.ISO_8859_1));
            remoteOut.flush();

            Thread t1 = new Thread(() -> pipe(clientIn, remoteOut));
            Thread t2 = new Thread(() -> pipe(remoteIn, clientOut));
            t1.start();
            t2.start();
            try {
                t2.join();
            } catch (InterruptedException ignored) {
            }
        }
    }

    private InputStream getIn(Socket s) {
        try { return s.getInputStream(); } catch (IOException e) { return null; }
    }

    private OutputStream getOut(Socket s) {
        try { return s.getOutputStream(); } catch (IOException e) { return null; }
    }

    private void pipe(InputStream in, OutputStream out) {
        if (in == null || out == null) return;
        byte[] buffer = new byte[8192];
        int len;
        try {
            while ((len = in.read(buffer)) != -1) {
                out.write(buffer, 0, len);
                out.flush();
            }
        } catch (IOException ignored) {
        }
    }

    private String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int prev = -1;
        int curr;
        while ((curr = in.read()) != -1) {
            if (curr == '\n') {
                byte[] bytes = baos.toByteArray();
                int len = bytes.length;
                if (len > 0 && bytes[len - 1] == '\r') {
                    len--;
                }
                return new String(bytes, 0, len, StandardCharsets.ISO_8859_1);
            }
            baos.write(curr);
            prev = curr;
        }
        if (baos.size() == 0) return null;
        return baos.toString(StandardCharsets.ISO_8859_1.name());
    }
}
