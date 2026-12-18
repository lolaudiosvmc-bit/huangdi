package com.emperor.proxy;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class WebControlServer {
    public interface ControlCallback {
        boolean isProxyRunning();
        int getProxyPort();
        String startProxy(int port);
        String stopProxy();
        String restartProxy(int port);
    }

    private final int webPort;
    private final ControlCallback callback;
    private ServerSocket serverSocket;
    private volatile boolean running = false;
    private ExecutorService executor;

    public WebControlServer(int webPort, ControlCallback callback) {
        this.webPort = webPort;
        this.callback = callback;
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket(webPort);
        running = true;
        executor = Executors.newCachedThreadPool();

        Thread acceptThread = new Thread(() -> {
            while (running && !serverSocket.isClosed()) {
                try {
                    Socket client = serverSocket.accept();
                    executor.execute(() -> handleRequest(client));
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

    private void handleRequest(Socket clientSocket) {
        try (Socket client = clientSocket) {
            client.setSoTimeout(10000);
            BufferedReader reader = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
            OutputStream out = client.getOutputStream();

            String requestLine = reader.readLine();
            if (requestLine == null || requestLine.isEmpty()) return;

            // Consume headers
            String headerLine;
            while ((headerLine = reader.readLine()) != null && !headerLine.isEmpty()) {
                // ignore
            }

            String[] parts = requestLine.split(" ");
            if (parts.length < 2) return;
            String fullPath = parts[1];

            String message = "";
            if (fullPath.startsWith("/start")) {
                int port = parsePortParam(fullPath, callback.getProxyPort());
                message = callback.startProxy(port);
                sendRedirect(out, "/?msg=" + urlEncode(message));
                return;
            } else if (fullPath.startsWith("/stop")) {
                message = callback.stopProxy();
                sendRedirect(out, "/?msg=" + urlEncode(message));
                return;
            } else if (fullPath.startsWith("/restart")) {
                int port = parsePortParam(fullPath, callback.getProxyPort());
                message = callback.restartProxy(port);
                sendRedirect(out, "/?msg=" + urlEncode(message));
                return;
            }

            if (fullPath.contains("msg=")) {
                int idx = fullPath.indexOf("msg=");
                message = urlDecode(fullPath.substring(idx + 4));
            }

            String html = buildDashboardHtml(message);
            byte[] body = html.getBytes(StandardCharsets.UTF_8);
            String responseHeaders = "HTTP/1.1 200 OK\r\n"
                    + "Content-Type: text/html; charset=UTF-8\r\n"
                    + "Content-Length: " + body.length + "\r\n"
                    + "Connection: close\r\n\r\n";
            out.write(responseHeaders.getBytes(StandardCharsets.US_ASCII));
            out.write(body);
            out.flush();
        } catch (Exception ignored) {
        }
    }

    private void sendRedirect(OutputStream out, String location) throws IOException {
        String response = "HTTP/1.1 302 Found\r\n"
                + "Location: " + location + "\r\n"
                + "Content-Length: 0\r\n"
                + "Connection: close\r\n\r\n";
        out.write(response.getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    private int parsePortParam(String fullPath, int fallback) {
        int qIdx = fullPath.indexOf("port=");
        if (qIdx == -1) return fallback;
        String sub = fullPath.substring(qIdx + 5);
        int ampIdx = sub.indexOf('&');
        if (ampIdx != -1) sub = sub.substring(0, ampIdx);
        try {
            int p = Integer.parseInt(sub.trim());
            if (p >= 1024 && p <= 65535 && p != webPort) {
                return p;
            }
        } catch (NumberFormatException ignored) {
        }
        return fallback;
    }

    private String urlEncode(String s) {
        try {
            return java.net.URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private String urlDecode(String s) {
        try {
            return java.net.URLDecoder.decode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private String buildDashboardHtml(String message) {
        boolean isRunning = callback.isProxyRunning();
        int port = callback.getProxyPort();
        List<String> ips = NetworkUtils.getLocalIpv4List();

        StringBuilder ipHtml = new StringBuilder();
        if (ips.isEmpty()) {
            ipHtml.append("<li>Không tìm thấy IP cục bộ</li>");
        } else {
            for (String ip : ips) {
                ipHtml.append("<li>").append(ip).append("</li>");
            }
        }

        String statusBadge = isRunning
                ? "<span class='badge on'>ĐANG BẬT (Cổng " + port + ")</span>"
                : "<span class='badge off'>ĐANG TẮT</span>";

        String msgHtml = (message != null && !message.isEmpty())
                ? "<div class='msg'>" + message + "</div>"
                : "";

        return "<!DOCTYPE html><html lang='vi'><head><meta charset='UTF-8'>"
                + "<meta name='viewport' content='width=device-width, initial-scale=1.0'>"
                + "<title>皇帝 - Điều khiển Proxy từ xa</title>"
                + "<style>"
                + "body{font-family:sans-serif;background:#f4f5f7;margin:0;padding:24px;color:#222;}"
                + ".card{max-width:460px;margin:0 auto;background:#fff;border-radius:12px;padding:24px;box-shadow:0 4px 14px rgba(0,0,0,0.08);}"
                + "h1{margin:0 0 16px;font-size:24px;color:#8B6508;}"
                + ".row{margin-bottom:16px;}"
                + ".badge{display:inline-block;padding:6px 12px;border-radius:20px;font-weight:bold;font-size:14px;}"
                + ".on{background:#e6f4ea;color:#137333;}"
                + ".off{background:#fce8e6;color:#c5221f;}"
                + ".msg{background:#e8f0fe;color:#1967d2;padding:10px 12px;border-radius:8px;margin-bottom:16px;font-size:14px;}"
                + "label{display:block;font-size:14px;margin-bottom:6px;font-weight:bold;}"
                + "input[type=number]{width:100%;box-sizing:border-box;padding:10px;border:1px solid #ccc;border-radius:8px;font-size:16px;margin-bottom:14px;}"
                + ".btns{display:flex;gap:10px;flex-wrap:wrap;}"
                + "button,a.btn{flex:1;text-align:center;padding:12px 16px;border:none;border-radius:8px;font-size:15px;font-weight:bold;cursor:pointer;text-decoration:none;color:#fff;}"
                + ".btn-on{background:#1e8e3e;}"
                + ".btn-off{background:#d93025;}"
                + ".btn-re{background:#b8860b;}"
                + "ul{background:#f8f9fa;padding:12px 12px 12px 28px;border-radius:8px;margin:8px 0 0;}"
                + "</style></head><body>"
                + "<div class='card'>"
                + "<h1>皇帝 Control Panel</h1>"
                + msgHtml
                + "<div class='row'>Trạng thái Proxy: " + statusBadge + "</div>"
                + "<form action='/start' method='GET'>"
                + "<label for='port'>Cổng Proxy (HTTP / HTTPS):</label>"
                + "<input type='number' id='port' name='port' value='" + port + "' min='1024' max='65535'>"
                + "<div class='btns'>"
                + "<button type='submit' class='btn-on'>BẬT PROXY</button>"
                + "<button type='submit' formaction='/restart' class='btn-re'>KHỞI ĐỘNG LẠI</button>"
                + "<a href='/stop' class='btn btn-off'>TẮT PROXY</a>"
                + "</div></form>"
                + "<div class='row' style='margin-top:20px;'><b>Danh sách IP điện thoại:</b><ul>"
                + ipHtml
                + "</ul></div>"
                + "<div style='margin-top:12px;font-size:12px;color:#666;'>Web điều khiển chạy độc lập trên cổng " + webPort + ". Dù tắt Proxy bạn vẫn vào được trang này để bật lại.</div>"
                + "</div></body></html>";
    }
}
