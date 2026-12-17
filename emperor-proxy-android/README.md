# 皇帝 (Emperor Proxy)

Ứng dụng Android tạo máy chủ **HTTP / HTTPS Proxy** không cần root.

## Cách xuất file APK tự động bằng GitHub Actions
1. Tạo một repository mới trên GitHub (Public hoặc Private đều được).
2. Giải nén file zip này và tải toàn bộ thư mục/file lên repository đó (nhớ giữ nguyên thư mục `.github/workflows/build-apk.yml`).
3. Vào tab **Actions** trên GitHub > chờ workflow **Build Android APK** chạy xong (khoảng 2 phút).
4. Bấm vào lần chạy đó, kéo xuống mục **Artifacts** và tải `emperor-proxy-apk` về, giải nén lấy file `app-debug.apk` để cài lên điện thoại Android.
