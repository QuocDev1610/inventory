# Hướng dẫn Triển khai Inventory Pro Store lên Server & Tên miền thật

Tài liệu này hướng dẫn đưa toàn bộ hệ thống **Inventory Pro Store** (Gian hàng Thương mại Dịch vụ + Quản trị Kho + Dự báo ML/AI) lên VPS Linux (Ubuntu 22.04/24.04) có gắn tên miền thật và chứng chỉ HTTPS miễn phí (Let's Encrypt).

---

## Chuẩn bị trước khi triển khai
1. **Tên miền (Domain):** Ví dụ `yourdomain.com` đã trỏ bản ghi DNS loại `A`:
   - `@` → `<IP_VPS_CỦA_BẠN>`
   - `www` → `<IP_VPS_CỦA_BẠN>`
2. **VPS Linux:** Tối thiểu 1–2 vCPU, 2 GB RAM, 20 GB SSD (Ubuntu 22.04/24.04).

---

## Cách 1: Triển khai nhanh bằng Docker Compose (Khuyên dùng — 5 phút)

### Bước 1: Cài Docker & Nginx trên VPS
```bash
sudo apt update && sudo apt install -y docker.io docker-compose-plugin nginx certbot python3-certbot-nginx
sudo systemctl enable --now docker nginx
```

### Bước 2: Tải mã nguồn & cấu hình `.env`
```bash
git clone https://github.com/QuocDev1610/inventory.git
cd inventory/project
cp .env.example .env
nano .env
```
Trong file `.env`, cập nhật các giá trị thật:
- `DB_ROOT_PASSWORD` và `DB_PASSWORD`: đổi sang mật khẩu mạnh.
- `APP_CORS_ORIGINS=https://yourdomain.com,https://www.yourdomain.com`
- `GEMINI_API_KEY=...` (nếu dùng Trợ lý AI Gemini trực tuyến).
- `PAY_BANK_ID`, `PAY_ACCOUNT_NO`, `PAY_ACCOUNT_NAME`: thông tin nhận chuyển khoản VietQR của bạn.
- Nếu chạy test tạm bằng IP (chưa có HTTPS), tạm đặt `COOKIE_SECURE=false`; sau khi cài SSL đổi lại `COOKIE_SECURE=true`.

### Bước 3: Build và khởi chạy hệ thống (MySQL + Spring Boot)
```bash
sudo docker compose up -d --build
```
Kiểm tra trạng thái hoạt động:
```bash
sudo docker compose ps
curl http://127.0.0.1:8080/health
```
Kết quả trả về `{"status":"UP","service":"inventory-pro-store",...}` là ứng dụng đã chạy thành công (CSDL tự nạp dữ liệu mẫu 18 sản phẩm Apple và tài khoản mẫu).

### Bước 4: Gắn Tên miền & Bật HTTPS tự động (Nginx + Let's Encrypt)
```bash
sudo cp deploy/nginx.conf /etc/nginx/sites-available/inventory-pro
sudo sed -i 's/yourdomain.com/tenmiencuaban.com/g' /etc/nginx/sites-available/inventory-pro
sudo ln -sf /etc/nginx/sites-available/inventory-pro /etc/nginx/sites-enabled/
sudo rm -f /etc/nginx/sites-enabled/default
sudo nginx -t && sudo systemctl reload nginx

# Cấp chứng chỉ SSL miễn phí & tự động chuyển hướng HTTPS
sudo certbot --nginx -d tenmiencuaban.com -d www.tenmiencuaban.com
```

---

## Cách 2: Chạy trực tiếp bằng Java (Không dùng Docker)

1. Cài Java 17, Maven và MySQL 8 trên VPS.
2. Tạo CSDL `inventory` và nạp file `src/main/resources/inventory_sample_data.sql`.
3. Build file WAR thực thi:
   ```bash
   mvn clean package -DskipTests
   ```
4. Chạy với profile `prod`:
   ```bash
   export SPRING_PROFILES_ACTIVE=prod
   export DB_URL="jdbc:mysql://localhost:3306/inventory?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Ho_Chi_Minh"
   export DB_USERNAME="inventory_app"
   export DB_PASSWORD="your_strong_password"
   export APP_UPLOAD_DIR="/var/app/uploads"
   export APP_CORS_ORIGINS="https://tenmiencuaban.com"
   java -Xms256m -Xmx512m -jar target/Project-1.0-SNAPSHOT.war
   ```

---

## Danh sách kiểm tra bảo mật trước khi công khai Domain
- [ ] Đổi mật khẩu tài khoản `admin` ngay sau lần đăng nhập đầu tiên (`/profile`).
- [ ] Bật `COOKIE_SECURE=true` sau khi đã kích hoạt HTTPS.
- [ ] Kiểm tra các đường dẫn công khai hoạt động:
  - `https://tenmiencuaban.com/shop` (Gian hàng)
  - `https://tenmiencuaban.com/health` (Giám sát Uptime)
  - `https://tenmiencuaban.com/robots.txt` & `https://tenmiencuaban.com/sitemap.xml` (SEO Google)
  - Thử truy cập một link sai (VD: `/abc-404`) để xác nhận trang lỗi tùy chỉnh hiển thị gọn đẹp, không lộ stacktrace.
