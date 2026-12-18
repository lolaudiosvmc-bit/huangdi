package com.emperor.proxy;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.List;

public class MainActivity extends AppCompatActivity {
    private TextView tvWebStatus;
    private TextView tvProxyStatus;
    private TextView tvIpList;
    private EditText etPort;
    private Button btnToggleProxy;
    private Button btnToggleService;
    private Button btnRefreshIp;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable uiRefresher = new Runnable() {
        @Override
        public void run() {
            updateUi();
            uiHandler.postDelayed(this, 1500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvWebStatus = findViewById(R.id.tvWebStatus);
        tvProxyStatus = findViewById(R.id.tvProxyStatus);
        tvIpList = findViewById(R.id.tvIpList);
        etPort = findViewById(R.id.etPort);
        btnToggleProxy = findViewById(R.id.btnToggleProxy);
        btnToggleService = findViewById(R.id.btnToggleService);
        btnRefreshIp = findViewById(R.id.btnRefreshIp);

        etPort.setText(String.valueOf(ProxyService.currentPort));
        requestNotificationPermission();

        // Automatically start Web Control Service when opening app
        if (!ProxyService.isServiceRunning) {
            sendServiceCommand(ProxyService.ACTION_START_SERVICE, ProxyService.currentPort);
        }

        btnToggleProxy.setOnClickListener(v -> {
            if (ProxyService.isProxyRunning) {
                sendServiceCommand(ProxyService.ACTION_STOP_PROXY, ProxyService.currentPort);
            } else {
                int port = parsePortInput();
                if (port == -1) return;
                sendServiceCommand(ProxyService.ACTION_START_PROXY, port);
            }
            uiHandler.postDelayed(this::updateUi, 300);
        });

        btnToggleService.setOnClickListener(v -> {
            if (ProxyService.isServiceRunning) {
                stopService(new Intent(this, ProxyService.class));
                ProxyService.isServiceRunning = false;
                ProxyService.isProxyRunning = false;
            } else {
                int port = parsePortInput();
                if (port == -1) port = 8080;
                sendServiceCommand(ProxyService.ACTION_START_SERVICE, port);
            }
            uiHandler.postDelayed(this::updateUi, 300);
        });

        btnRefreshIp.setOnClickListener(v -> refreshIps());
    }

    private int parsePortInput() {
        String portStr = etPort.getText().toString().trim();
        try {
            int port = Integer.parseInt(portStr);
            if (port < 1024 || port > 65535) {
                Toast.makeText(this, "Cổng phải từ 1024 đến 65535", Toast.LENGTH_SHORT).show();
                return -1;
            }
            if (port == ProxyService.WEB_PORT) {
                Toast.makeText(this, "Cổng 8081 dành cho Web điều khiển, hãy chọn cổng khác", Toast.LENGTH_SHORT).show();
                return -1;
            }
            return port;
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Cổng không hợp lệ", Toast.LENGTH_SHORT).show();
            return -1;
        }
    }

    private void sendServiceCommand(String action, int port) {
        Intent serviceIntent = new Intent(this, ProxyService.class);
        serviceIntent.setAction(action);
        serviceIntent.putExtra(ProxyService.EXTRA_PORT, port);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateUi();
        refreshIps();
        uiHandler.post(uiRefresher);
    }

    @Override
    protected void onPause() {
        super.onPause();
        uiHandler.removeCallbacks(uiRefresher);
    }

    private void updateUi() {
        if (ProxyService.isServiceRunning) {
            tvWebStatus.setText("Web điều khiển (cổng " + ProxyService.WEB_PORT + "): ĐANG CHẠY 24/7");
            btnToggleService.setText("TẮT HẲN WEB ĐIỀU KHIỂN");
        } else {
            tvWebStatus.setText("Web điều khiển (cổng " + ProxyService.WEB_PORT + "): Đang tắt");
            btnToggleService.setText("BẬT WEB ĐIỀU KHIỂN 24/7");
        }

        if (ProxyService.isProxyRunning) {
            tvProxyStatus.setText("Proxy HTTP/HTTPS: ĐANG BẬT (Cổng " + ProxyService.currentPort + ")");
            btnToggleProxy.setText("TẮT PROXY");
            etPort.setEnabled(false);
        } else {
            tvProxyStatus.setText("Proxy HTTP/HTTPS: Đang tắt");
            btnToggleProxy.setText("BẬT PROXY");
            etPort.setEnabled(true);
        }
    }

    private void refreshIps() {
        List<String> rawIps = NetworkUtils.getRawIpv4List();
        if (rawIps.isEmpty()) {
            tvIpList.setText("Chưa kết nối Wi-Fi hoặc Hotspot.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String ip : rawIps) {
            sb.append("Web: http://").append(ip).append(":").append(ProxyService.WEB_PORT).append("\n");
            sb.append("Proxy: ").append(ip).append(":").append(ProxyService.currentPort).append("\n\n");
        }
        tvIpList.setText(sb.toString().trim());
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
