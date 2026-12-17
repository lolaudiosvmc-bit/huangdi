package com.emperor.proxy;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private TextView tvStatus;
    private TextView tvIpList;
    private EditText etPort;
    private Button btnToggle;
    private Button btnRefreshIp;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        tvIpList = findViewById(R.id.tvIpList);
        etPort = findViewById(R.id.etPort);
        btnToggle = findViewById(R.id.btnToggle);
        btnRefreshIp = findViewById(R.id.btnRefreshIp);

        requestNotificationPermission();
        updateUi();
        refreshIps();

        btnToggle.setOnClickListener(v -> {
            if (ProxyService.isRunning) {
                stopService(new Intent(this, ProxyService.class));
                ProxyService.isRunning = false;
                updateUi();
            } else {
                String portStr = etPort.getText().toString().trim();
                int port = 8080;
                try {
                    port = Integer.parseInt(portStr);
                    if (port < 1024 || port > 65535) {
                        Toast.makeText(this, "Cổng phải từ 1024 đến 65535", Toast.LENGTH_SHORT).show();
                        return;
                    }
                } catch (NumberFormatException e) {
                    Toast.makeText(this, "Cổng không hợp lệ", Toast.LENGTH_SHORT).show();
                    return;
                }

                Intent serviceIntent = new Intent(this, ProxyService.class);
                serviceIntent.putExtra(ProxyService.EXTRA_PORT, port);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent);
                } else {
                    startService(serviceIntent);
                }
                ProxyService.isRunning = true;
                ProxyService.currentPort = port;
                updateUi();
            }
        });

        btnRefreshIp.setOnClickListener(v -> refreshIps());
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateUi();
        refreshIps();
    }

    private void updateUi() {
        if (ProxyService.isRunning) {
            tvStatus.setText("Trạng thái: ĐANG CHẠY (Cổng " + ProxyService.currentPort + ")");
            btnToggle.setText("TẮT PROXY");
            etPort.setEnabled(false);
        } else {
            tvStatus.setText("Trạng thái: Đang tắt");
            btnToggle.setText("BẬT PROXY");
            etPort.setEnabled(true);
        }
    }

    private void refreshIps() {
        StringBuilder sb = new StringBuilder();
        try {
            List<NetworkInterface> interfaces = Collections.list(NetworkInterface.getNetworkInterfaces());
            for (NetworkInterface intf : interfaces) {
                if (!intf.isUp() || intf.isLoopback()) continue;
                List<InetAddress> addrs = Collections.list(intf.getInetAddresses());
                for (InetAddress addr : addrs) {
                    if (!addr.isLoopbackAddress() && addr instanceof Inet4Address) {
                        sb.append(intf.getName()).append(": ").append(addr.getHostAddress()).append("\n");
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (sb.length() == 0) {
            tvIpList.setText("Chưa kết nối Wi-Fi hoặc Hotspot.");
        } else {
            tvIpList.setText(sb.toString().trim());
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }
    }
}
