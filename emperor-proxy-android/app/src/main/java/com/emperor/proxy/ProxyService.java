package com.emperor.proxy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.io.IOException;

public class ProxyService extends Service {
    public static final String CHANNEL_ID = "emperor_proxy_channel";
    public static final String PREFS_NAME = "emperor_prefs";
    public static final String KEY_PORT = "proxy_port";

    public static final String ACTION_START_SERVICE = "com.emperor.proxy.START_SERVICE";
    public static final String ACTION_START_PROXY = "com.emperor.proxy.START_PROXY";
    public static final String ACTION_STOP_PROXY = "com.emperor.proxy.STOP_PROXY";
    public static final String EXTRA_PORT = "extra_port";

    public static final int WEB_PORT = 8081;

    public static volatile boolean isServiceRunning = false;
    public static volatile boolean isProxyRunning = false;
    public static volatile int currentPort = 8080;

    private HttpProxyServer proxyServer;
    private WebControlServer webControlServer;

    @Override
    public void onCreate() {
        super.onCreate();
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        currentPort = prefs.getInt(KEY_PORT, 8080);
        createNotificationChannel();
        startForeground(1, buildNotification());
        startWebControlServer();
        isServiceRunning = true;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (webControlServer == null) {
            startWebControlServer();
        }
        isServiceRunning = true;

        String action = intent != null ? intent.getAction() : ACTION_START_SERVICE;
        if (intent != null && intent.hasExtra(EXTRA_PORT)) {
            int p = intent.getIntExtra(EXTRA_PORT, currentPort);
            if (p >= 1024 && p <= 65535 && p != WEB_PORT) {
                currentPort = p;
                savePort(p);
            }
        }

        if (ACTION_START_PROXY.equals(action)) {
            startProxyInternal(currentPort);
        } else if (ACTION_STOP_PROXY.equals(action)) {
            stopProxyInternal();
        }

        updateNotification();
        return START_STICKY;
    }

    private void startWebControlServer() {
        if (webControlServer != null) return;
        webControlServer = new WebControlServer(WEB_PORT, new WebControlServer.ControlCallback() {
            @Override
            public boolean isProxyRunning() {
                return isProxyRunning;
            }

            @Override
            public int getProxyPort() {
                return currentPort;
            }

            @Override
            public String startProxy(int port) {
                return startProxyInternal(port);
            }

            @Override
            public String stopProxy() {
                return stopProxyInternal();
            }

            @Override
            public String restartProxy(int port) {
                stopProxyInternal();
                return startProxyInternal(port);
            }
        });
        try {
            webControlServer.start();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private synchronized String startProxyInternal(int port) {
        if (port == WEB_PORT) {
            return "Lỗi: Cổng " + WEB_PORT + " đang dùng cho Web điều khiển.";
        }
        if (proxyServer != null) {
            proxyServer.stop();
            proxyServer = null;
        }
        currentPort = port;
        savePort(port);
        proxyServer = new HttpProxyServer(port);
        try {
            proxyServer.start();
            isProxyRunning = true;
            updateNotification();
            return "Đã BẬT Proxy trên cổng " + port;
        } catch (IOException e) {
            isProxyRunning = false;
            updateNotification();
            return "Lỗi không mở được cổng " + port + ": " + e.getMessage();
        }
    }

    private synchronized String stopProxyInternal() {
        if (proxyServer != null) {
            proxyServer.stop();
            proxyServer = null;
        }
        isProxyRunning = false;
        updateNotification();
        return "Đã TẮT Proxy (Web điều khiển cổng " + WEB_PORT + " vẫn chạy)";
    }

    private void savePort(int port) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit().putInt(KEY_PORT, port).apply();
    }

    private Notification buildNotification() {
        Intent notifIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, notifIntent, PendingIntent.FLAG_IMMUTABLE
        );

        String text = isProxyRunning
                ? "Proxy: BẬT (:" + currentPort + ") | Web: :" + WEB_PORT
                : "Proxy: TẮT | Web điều khiển: :" + WEB_PORT;

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("皇帝 đang chạy ngầm")
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();
    }

    private void updateNotification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(1, buildNotification());
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isServiceRunning = false;
        isProxyRunning = false;
        if (proxyServer != null) {
            proxyServer.stop();
            proxyServer = null;
        }
        if (webControlServer != null) {
            webControlServer.stop();
            webControlServer = null;
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "皇帝 Proxy & Web Control",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }
}
