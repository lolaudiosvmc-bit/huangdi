package com.emperor.proxy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.io.IOException;

public class ProxyService extends Service {
    public static final String CHANNEL_ID = "emperor_proxy_channel";
    public static final String EXTRA_PORT = "extra_port";
    public static volatile boolean isRunning = false;
    public static volatile int currentPort = 8080;

    private HttpProxyServer proxyServer;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        int port = 8080;
        if (intent != null) {
            port = intent.getIntExtra(EXTRA_PORT, 8080);
        }
        currentPort = port;

        createNotificationChannel();
        Intent notifIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, notifIntent, PendingIntent.FLAG_IMMUTABLE
        );

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("皇帝 Proxy đang chạy")
                .setContentText("HTTP / HTTPS Proxy trên cổng " + port)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();

        startForeground(1, notification);

        if (proxyServer != null) {
            proxyServer.stop();
        }

        proxyServer = new HttpProxyServer(port);
        try {
            proxyServer.start();
            isRunning = true;
        } catch (IOException e) {
            isRunning = false;
            stopSelf();
        }

        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
        if (proxyServer != null) {
            proxyServer.stop();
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
                    "皇帝 Proxy Service",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }
}
