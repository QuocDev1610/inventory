# 🎯 HƯỚNG DẪN DEMO & BẢO VỆ ĐỒ ÁN — INVENTORY PRO STORE & WAREHOUSE SUITE

> **Tên hệ thống:** Inventory Pro — Hệ thống Thương mại Điện tử Thiết bị Apple VN/A tích hợp Quản trị Kho vận thông minh (E-Commerce × ACID Inventory Management).  
> **Nền tảng kỹ thuật:** Spring Boot 2.7 · Spring MVC · Thymeleaf SSR · Hibernate/JPA · MySQL 8 · HikariCP · Vanilla ES6 + Bootstrap 5 · Three.js / WebGL 3D (`.glb`).  
> **Thời lượng trình bày khuyến nghị:** 10–15 phút (6 phút Luồng Khách hàng + 6 phút Luồng Quản trị/Kho + 3 phút Q&A).

---

## 1. Tổng quan & Điểm sáng của hệ thống (Selling Points)

### 1.1. Kiến trúc Unified Commerce (Bán hàng gắn liền Kho thực tế)
Khác với các website bán hàng thông thường chỉ lưu một cột `quantity` rời rạc, **Inventory Pro** hợp nhất **Gian hàng bán lẻ (Storefront)** và **Hệ thống quản trị kho (WMS)** trên cùng một cơ sở dữ liệu quan hệ theo nguyên tắc **giao dịch ACID**:
- Mọi thao tác **Duyệt đơn hàng**, **Lập phiếu nhập/xuất kho**, **Kiểm kê cân bằng kho**, và **Hủy đơn hoàn kho** đều đi qua một điểm kiểm soát duy nhất (`ProductinStockService.adjustStock`) và ghi nhận **nhật ký biến động lịch sử (`History`)** đầy đủ.
- **Không bao giờ âm kho:** Nếu bất kỳ dòng hàng nào trong đơn vượt quá tồn thực tế, giao dịch `@Transactional(rollbackFor = Exception.class)` lập tức rollback toàn bộ đơn và các phiếu xuất kho sinh ra trước đó.
- **Tự động vô hiệu hóa Cache (`ShopCatalogService.evictCache()`):** Ngay khi Admin nhập/xuất kho, cập nhật giá, duyệt đơn hay bật Flash Sale, tồn kho và giá bán ngoài gian hàng được làm mới tức thì.

### 1.2. Các điểm "ăn tiền" về mặt Nghiệp vụ (Business Highlights)
| Nhóm nghiệp vụ | Điểm nổi bật khi trình bày với Giảng viên |
| :--- | :--- |
| **Flash Sale giữ suất 15 phút & Chống bán lố** | Bấm **Mua ngay** Flash Sale sẽ giữ suất cứng 15 phút (đồng hồ đếm ngược thời gian thực) với cơ chế **khóa đồng thời theo từng sản phẩm (`productLocks`)**. Nếu khách không đặt hàng sau 15 phút, `@Scheduled` tự thu hồi suất trả về gian hàng. |
| **Phân loại hàng chuẩn bán lẻ Apple** | Tự động áp quy tắc kinh doanh: từ **iPhone 15 trở xuống** gắn nhãn vàng **♻ Like New 99%** (tự lọc bỏ chữ *"nguyên seal"* trong mô tả), từ **iPhone 16 / 17 / 18 / iPhone Duo Fold, iPad, MacBook** gắn nhãn xanh **✓ Mới 100% VN/A**. |
| **Chính sách Giá, Voucher & Thành viên VIP** | Hỗ trợ đồng thời: Giảm giá Flash Sale + Mã Voucher (`APPLE10`, `NOEL2026`, mã 1 lần `WELCOME500K` kiểm tra theo cả `userId` lẫn SĐT) + Phân hạng Thành viên tự động (**Mới / Bạc / Vàng / Kim Cương**) & tích/tiêu điểm thưởng (**chỉ cộng điểm khi đơn `COMPLETED`**). |
| **Đa phương thức thanh toán thực tế** | 3 hình thức: **COD** (chỉ cho phép xác nhận `PAID` sau khi giao thành công), **VietQR** (tự sinh QR đúng số tiền + mã đơn + đồng hồ đếm ngược + webhook tự đối soát SePay/Casso), và **Trả góp 0%** (tự khóa khi đơn dưới `3.000.000 ₫`, chọn kỳ hạn 3/6/12 tháng). |
| **Chứng từ Doanh nghiệp & Bảo hành QR/Barcode** | Khi Admin xác nhận thanh toán, hệ thống mở khóa **Phiếu đơn hàng** tích hợp **Mã vạch ISO Code 128B/C thuần Java** & **QR ký số xác thực**, cùng **Hóa đơn GTGT điện tử** có thể in PDF và gửi trực tiếp về **Gmail thật (SMTP)**. Trang Bảo hành hỗ trợ **quét Camera / tải ảnh / máy quét USB** tự tra cứu thông minh. |
| **Quản trị kho & AI thông minh** | **Cảnh báo tồn tối thiểu**, **Dự báo nhu cầu nhập kho (`DemandForecastService`)**, **Sinh banner Voucher tự động (`VoucherBannerGenerator`)**, **Trợ lý AI mua sắm** cho khách và **Trợ lý AI điều phối kho** cho quản trị viên. |

### 1.3. Điểm sáng về Bảo mật & Chất lượng Kỹ thuật (Technical Highlights)
- **Phân quyền động RBAC (Role-Based Access Control):** 4 vai trò (`ADMIN`, `MANAGER`, `STAFF`, `CUSTOMER`) kiểm soát theo từng URL trong bảng `menu` & `auth` thông qua `SecurityFilter` (`HandlerInterceptor`).
- **Bảo mật xác thực:** Mật khẩu mã hóa **BCrypt**, chống **Session Fixation** (tạo session mới khi login), chặn **Open Redirect** (`//evil.com`), chặn **Path Traversal** khi upload ảnh (UUID filename + whitelist MIME/extension), HTTP Security Headers (`X-Frame-Options`, `X-Content-Type-Options`, `Permissions-Policy: camera=(self)`), và bảo vệ **không cho tự xóa tài khoản đang đăng nhập hoặc tài khoản `admin` gốc**.
- **Trải nghiệm UI/UX hiện đại:** Hero Banner Executive Dark Titanium tích hợp **mô hình 3D `.glb` xoay 360°** (riêng iPhone Duo Fold có nút **▶ Mở / Gập** hoạt ảnh thực), tìm kiếm nhanh `⌘K / Ctrl+K`, giỏ hàng đồng bộ đa thiết bị xuống MySQL (`UserCartItem`), và bộ **27 kịch bản Unit Test tự động** kiểm chứng toàn bộ nghiệp vụ lõi.

---

## 2. Chuẩn bị trước khi Demo

### 2.1. Danh sách Tài khoản Kiểm thử (Mật khẩu chung: `123456`)
| Vai trò | Tên đăng nhập | Mật khẩu | Họ tên hiển thị | Phạm vi quyền hạn khi Demo |
| :--- | :--- | :--- | :--- | :--- |
| **Quản trị viên (Admin)** | `admin` | `123456` | Nguyễn Minh Quân | Toàn quyền: Dashboard, Flash Sale Studio, Duyệt đơn & xuất kho, Nhập/Xuất/Kiểm kê, Voucher, Bảo hành, Phân quyền User/Role/Menu. |
| **Quản lý kho (Manager)** | `manager` | `123456` | Trần Thu Hà | Quản lý hàng hóa, kho vận, nhà cung cấp, xem danh sách User; **bị chặn** truy cập Role & Menu (dùng để demo RBAC). |
| **Nhân viên kho (Staff)** | `staff` | `123456` | Lê Hoàng Nam | Lập phiếu nhập/xuất kho & kiểm kê; không có quyền quản trị người dùng/phân quyền. |
| **Khách hàng (Customer)** | `customer` | `123456` | Phạm Minh Anh | Mua sắm, giữ suất Flash Sale, đặt hàng, theo dõi đơn, xem/tải Hóa đơn GTGT, tra cứu & gửi phiếu bảo hành. |

### 2.2. Dữ liệu mẫu (Seed Data) nên nắm rõ trước khi mở máy
- **Danh mục 26 SKU Apple:** Đầy đủ từ `iPhone 8 Like New` → `iPhone 18 Pro Max 512GB`, flagship **`iPhone Duo Fold 512GB Star White VN/A`** (`IPDUO-512-SW` — `46.990.000 ₫`), `MacBook Pro M4 14"` (`42.990.000 ₫`), `iPad Pro M4 13"` (`39.990.000 ₫`), và phụ kiện chính hãng (`Củ sạc 20W` `490.000 ₫` dùng để test chặn trả góp dưới 3 triệu).
- **4 Mã giảm giá sẵn có:**
  - `APPLE10`: Giảm **10%** (tối đa `2.000.000 ₫`), đơn từ `5.000.000 ₫`.
  - `WELCOME500K`: Giảm **`500.000 ₫`**, đơn từ `10.000.000 ₫` — **chỉ dùng 1 lần/khách hàng** (tài khoản `customer` đã dùng trên đơn mẫu → bấm áp lại sẽ bị hệ thống chặn ngay, rất hay để demo!).
  - `NOEL2026`: Giảm **`800.000 ₫`**, đơn từ `15.000.000 ₫`.
  - `FREESHIP100`: Giảm **`100.000 ₫`**, đơn từ `1.000.000 ₫`.
- **Đơn hàng mẫu đã hoàn thành & xuất hóa đơn:**
  - Mã đơn: **`DH-20261120-1001`** | SĐT: **`0909123456`** | Sản phẩm: `iPhone 16 Pro Max 256GB Titan Sa Mạc` | Trạng thái: `COMPLETED` / `PAID`.
  - Phiếu bảo hành mẫu: **`BH-20261201-101`** (Serial `DN8X4K92APPLE`).

### 2.3. Checklist mở sẵn trước giờ G (2 phút chuẩn bị)
1. Khởi chạy MySQL và ứng dụng Spring Boot (`http://localhost:8080`).
2. Mở **2 cửa sổ trình duyệt riêng biệt** (1 cửa sổ thường đăng nhập `admin`, 1 cửa sổ Ẩn danh/Incognito mở gian hàng `/` hoặc đăng nhập `customer`) để chuyển đổi nhanh mà không mất session.
3. Mở sẵn 2 tab chủ lực ở cửa sổ Admin:
   - Tab 1: `http://localhost:8080/dashboard` (Dashboard & Flash Sale Studio).
   - Tab 2: `http://localhost:8080/order/list/1` (Quản lý đơn hàng bán lẻ).
4. *(Tùy chọn)* Nếu muốn demo gửi Hóa đơn GTGT thật về Gmail và Trợ lý AI dùng Gemini, đảm bảo đã set biến môi trường `MAIL_USERNAME`, `MAIL_PASSWORD` (App Password 16 ký tự) và `GEMINI_API_KEY`. Nếu không có mạng/key, hệ thống tự chạy chế độ dự phòng (AI Rule-based thông minh theo dữ liệu DB thật + thông báo mô phỏng rõ ràng, không lỗi).

---

## 3. Kịch bản Demo từng bước trên giao diện (Step-by-step)

### PHẦN A — LUỒNG KHÁCH HÀNG (Cửa sổ Ẩn danh · ~6 phút)

#### Bước A1: Trải nghiệm Trang chủ, Hero 3D 360° & Bộ lọc thông minh
- **Thao tác bấm trên màn hình:**
  1. Truy cập `http://localhost:8080/` (hoặc `/shop`).
  2. Trên Hero Banner bên phải, bấm nút **↻ Xoay 3D 360°** để xoay trực tiếp mô hình **iPhone Duo Fold** bằng chuột; bấm **▶ Mở / Gập** để xem hoạt ảnh bản lề gập, rồi chuyển sang các máy khác (MacBook Pro M4, iPad Pro M4).
  3. Cuộn xuống lưới sản phẩm: chỉ vào nhãn xanh **✓ Mới 100%** (iPhone 16/17/18/Duo Fold) và nhãn vàng **♻ Like New 99%** (iPhone 15 trở xuống). Bấm nhanh bộ lọc **♻ Like New 99%** và thử gõ `Ctrl+K` (hoặc `⌘K`) tìm `"Pro Max"`.
- **Câu thoại ngắn cho giảng viên:**
  > *"Thưa thầy/cô, đây là gian hàng Apple VN/A của hệ thống. Điểm nổi bật về giao diện là khách hàng có thể tương tác xoay 3D 360° trực tiếp sản phẩm trên web và tự động phân tách chuẩn nghiệp vụ bán lẻ: từ iPhone 15 trở xuống hiển thị Like New 99%, từ iPhone 16 trở lên là hàng Mới 100% nguyên seal. Mọi con số tồn kho trên từng thẻ đều đồng bộ trực tiếp với kho thực tế."*
- **Cơ chế/logic đang chạy bên dưới:**
  - `ShopController.shopHome()` đọc dữ liệu từ `ShopCatalogService` (đã ghép bảng `ProductInfo` + `ProductInStock` + `ProductReview` + trạng thái Flash Sale).
  - `ShopProductView.isLikeNewProduct()` tự nhận diện thế hệ iPhone ≤ 15 (loại trừ phụ kiện), chuẩn hóa mô tả & badge.
  - Ô tìm kiếm `Ctrl+K` gọi `/api/shop/search` có `AbortController` chống race condition khi gõ nhanh.

#### Bước A2: Săn Flash Sale giữ suất 15 phút & Xem chi tiết biến thể
- **Thao tác bấm trên màn hình:**
  1. Ở khu vực **Flash Sale** trên trang chủ, bấm **Mua ngay** trên 1 sản phẩm đang chạy Flash Sale (hoặc vào trang chi tiết `/shop/product/{id}` của **iPhone Duo Fold** chọn dung lượng `512GB / 1TB`, đổi màu sắc và xem bảng ước tính trả góp 0%).
  2. Quan sát Mini-Cart trượt ra bên phải hiển thị badge đếm ngược **⏳ Giữ suất Flash Sale: 14:59** cùng thanh tiến độ mở khóa mã giảm giá.
- **Câu thoại ngắn cho giảng viên:**
  > *"Khi khách bấm Mua ngay sản phẩm Flash Sale, hệ thống không chỉ cộng vào giỏ mà lập tức giữ cứng 1 suất trong 15 phút với đồng hồ đếm ngược. Nếu hai khách cùng bấm vào suất cuối cùng, hệ thống có khóa đồng bộ để không bao giờ xảy ra tình trạng bán lố số suất."*
- **Cơ chế/logic đang chạy bên dưới:**
  - `CartController` gọi `FlashSaleService.claimFlashSaleStrict()` có khóa đồng thời `synchronized` theo từng `productId` (`productLocks`), tăng `flashSaleSold`, lưu `FlashHoldRecord` 15 phút và xóa cache gian hàng.
  - Nếu hết 15 phút khách không thanh toán, tác vụ nền `@Scheduled` (`scheduledReleaseExpiredHolds`) tự động nhả suất về kho Flash Sale.

#### Bước A3: Đăng nhập khách hàng & Kiểm tra Giỏ hàng bền vững
- **Thao tác bấm trên màn hình:**
  1. Bấm **Đăng nhập** trên góc phải → nhập `customer` / `123456` (hoặc bấm nút điền nhanh demo).
  2. Mở trang **Giỏ hàng** (`/cart`), bấm tăng/giảm số lượng, thử nhập vượt quá tồn kho để thấy hệ thống tự chặn và báo toast.
- **Câu thoại ngắn cho giảng viên:**
  > *"Sau khi đăng nhập, giỏ hàng trước đó của khách được tự động gộp và lưu bền vững xuống MySQL thay vì chỉ nằm tạm trên trình duyệt — thoát ra đăng nhập lại trên máy khác vẫn giữ nguyên giỏ hàng và suất Flash Sale."*
- **Cơ chế/logic đang chạy bên dưới:**
  - `loginController` xác thực bằng `HashingPassword.checkPassword` (BCrypt), tái tạo session chống Session Fixation, và gọi `UserCartService.mergeOnLogin()` đồng bộ giỏ hàng phiên với bảng `user_cart_item`.

#### Bước A4: Kiểm chứng nghiệp vụ Voucher, Hạng VIP & Trả góp 0% tại Checkout
- **Thao tác bấm trên màn hình:**
  1. Từ `/cart`, bấm **Tiến hành thanh toán** (`/checkout`).
  2. Thử chọn mã **`WELCOME500K`** → quan sát hệ thống báo lỗi đỏ ***"Mã ưu đãi khách mới chỉ áp dụng 1 lần"*** (vì tài khoản `customer` đã dùng ở đơn cũ).
  3. Chuyển sang chọn mã **`APPLE10`** → giá giảm ngay lập tức, cộng thêm **ưu đãi Hạng thành viên VIP** và tùy chọn **Dùng điểm thưởng**.
  4. Bấm chọn **Trả góp 0% lãi suất** → thử đổi kỳ hạn 3 / 6 / 12 tháng để thấy số tiền góp/tháng cập nhật realtime. *(Ghi chú thêm cho thầy: nếu giỏ hàng chỉ có Củ sạc 20W `490.000 ₫` < 3 triệu, tùy chọn Trả góp 0% tự động bị khóa ở cả UI lẫn Backend).*
  5. Chọn lại phương thức **Chuyển khoản nhanh qua mã VietQR**, bấm **Điền nhanh địa chỉ mẫu** và bấm **Xác nhận đặt hàng**.
- **Câu thoại ngắn cho giảng viên:**
  > *"Ở bước thanh toán, em áp dụng đầy đủ các ràng buộc thương mại điện tử thực tế: mã khách mới WELCOME500K bị chặn tái sử dụng theo cả tài khoản lẫn số điện thoại; khách cũ có hạng thành viên sẽ tự động được chiết khấu VIP và tích điểm thưởng; còn phương thức Trả góp 0% chỉ kích hoạt cho đơn từ 3 triệu trở lên."*
- **Cơ chế/logic đang chạy bên dưới:**
  - `VoucherService.validateForOrder()` truy vấn `SalesOrderDAO.hasCustomerUsedVoucher(userId, phone, code)` để chống lạm dụng mã khách mới.
  - `OrderService.placeOrder()` tính lại toàn bộ tiền ở phía server (không tin giá từ client), kiểm tra tồn kho, trừ lượt voucher, lưu `SalesOrder` (`PENDING` / `UNPAID`) và ghi lịch sử điểm thưởng.

#### Bước A5: Màn hình VietQR giữ chỗ & Thông báo đã chuyển khoản
- **Thao tác bấm trên màn hình:**
  1. Tại trang đặt hàng thành công (`/order-success/{orderCode}`), chỉ vào **mã VietQR động** chứa sẵn đúng số tiền + nội dung mã đơn và **đồng hồ đếm ngược 15 phút**.
  2. Bấm nút **Tôi đã chuyển khoản xong** → trạng thái đổi sang **`Chờ xác nhận CK` (`AWAITING_CONFIRM`)**.
  3. Lưu ý với thầy: lúc này nút **Xem Hóa đơn GTGT** chưa mở vì Admin chưa xác nhận đã nhận tiền (đúng quy trình kế toán thực tế).
- **Câu thoại ngắn cho giảng viên:**
  > *"Hệ thống tự sinh mã VietQR chuẩn ngân hàng với số tiền và mã đơn chính xác tuyệt đối. Khi khách báo đã chuyển khoản, đơn chuyển sang chờ đối soát — Hóa đơn GTGT và Phiếu xuất kho chỉ mở khóa sau khi kế toán/Admin xác nhận đã nhận tiền hoặc khi webhook ngân hàng bắn về."*
- **Cơ chế/logic đang chạy bên dưới:**
  - `OrderService.buildVietQrUrl()` tạo QR theo cấu hình `app.payment.*`; endpoint `/api/payment/vietqr-webhook` hỗ trợ đối soát tự động (SePay/Casso/PayOS) kèm kiểm tra secret token.
  - `shop-ui.js` tự động polling `/api/shop/orders/{code}/payment-status` mỗi 10s (tự dừng khi tab ẩn hoặc đơn đã thanh toán/hủy).

#### Bước A6: Hộp Thông báo Chuông, Hóa đơn GTGT, Phiếu đơn Code 128B & Bảo hành Điện tử
- **Thao tác bấm trên màn hình:**
  1. Bấm vào **biểu tượng Chuông Thông báo** trên thanh điều hướng → lọc nhanh theo tab **Chưa đọc** / **Hóa đơn GTGT**.
  2. Vào **Đơn hàng của tôi** (`/my-orders`), mở đơn mẫu đã hoàn thành **`DH-20261120-1001`**:
     - Bấm **Xem Phiếu đơn hàng** (`/my-orders/DH-20261120-1001/slip`) → chỉ rõ **Mã vạch Code 128B** và **QR Bảo hành ký số**.
     - Bấm **Xem Hóa đơn GTGT** (`/my-orders/DH-20261120-1001/invoice`) → xem bố cục chuẩn doanh nghiệp, nút in/tải PDF và gửi về Gmail.
  3. Vào trang **Bảo hành điện tử** (`/shop/warranty`):
     - Nhập mã **`DH-20261120-1001`** (hoặc bấm **Quét mã vạch / QR** chọn tải ảnh mã vạch phiếu đơn vừa lưu) → hệ thống mở thẳng chi tiết thời hạn bảo hành còn lại (thanh tiến độ ngày) không cần gõ lại SĐT vì đang đăng nhập đúng chủ đơn!
- **Câu thoại ngắn cho giảng viên:**
  > *"Mỗi đơn hàng đã thanh toán đều có bộ chứng từ chuẩn doanh nghiệp gồm Hóa đơn GTGT và Phiếu đơn hàng tích hợp mã vạch Code 128 chuẩn quốc tế viết thuần Java kèm mã QR ký số. Khách hàng hoặc kỹ thuật viên tại quầy chỉ cần giơ camera quét là tra ra ngay hạn bảo hành của từng máy."*
- **Cơ chế/logic đang chạy bên dưới:**
  - `OrderDocumentService.encodeCode128B()` sinh chuẩn ISO/IEC 15417 Code 128B/C SVG trực tiếp không phụ thuộc thư viện ngoài; `isValidWarrantyToken()` xác thực chữ ký QR theo đơn hàng.
  - `ServiceTicketService.lookupWarrantySmart()` nhận diện 3 ngữ cảnh tự mở khóa: chủ đơn (`OWNER`), nhân viên nội bộ (`STAFF`), hoặc khách vãng lai quét đúng QR ký số (`QR_TOKEN`); khách vãng lai chỉ có mã đơn thường sẽ bị yêu cầu nhập SĐT để bảo vệ quyền riêng tư.

---

### PHẦN B — LUỒNG QUẢN TRỊ VIÊN & KHO VẬN (Cửa sổ Admin · ~6 phút)

#### Bước B1: Dashboard Quản trị, Cảnh báo tồn kho & Dự báo nhu cầu nhập hàng
- **Thao tác bấm trên màn hình:**
  1. Chuyển sang cửa sổ Admin đang đăng nhập `admin` / `123456` tại `/dashboard`.
  2. Chỉ các chỉ số KPI tổng quan (Tổng SKU, Giá trị tồn kho, Đơn chờ duyệt, Cảnh báo sắp hết hàng `minStock`).
  3. Kéo xuống mục **Dự báo nhu cầu & Gợi ý nhập kho** và thử mở **Trợ lý AI Quản trị kho** (góc dưới phải) hỏi: *"Sản phẩm nào đang sắp hết hàng cần nhập gấp?"*.
- **Câu thoại ngắn cho giảng viên:**
  > *"Chuyển sang góc nhìn Quản trị kho: Dashboard cập nhật realtime doanh thu, giá trị hàng tồn và cảnh báo tự động những SKU xuống dưới ngưỡng tồn tối thiểu. Hệ thống còn phân tích tốc độ tiêu thụ thực tế để gợi ý số lượng cần nhập thêm cho từng dòng máy Apple."*
- **Cơ chế/logic đang chạy bên dưới:**
  - `DemandForecastService` phân tích lịch sử xuất kho (`History` / `Invoice`) để tính tốc độ bán bình quân ngày (`ADS`), số ngày tồn dự kiến (`DOS`) và sản lượng khuyến nghị nhập.
  - `AiInventoryAssistantService` truy vấn trực tiếp dữ liệu tồn kho, đơn hàng và dự báo từ MySQL để trả lời chính xác theo thời gian thực.

#### Bước B2: Điều phối Flash Sale Studio (Admin)
- **Thao tác bấm trên màn hình:**
  1. Ngay trên `/dashboard` tại khu vực **Flash Sale Studio**, chọn 1 sản phẩm, thử bấm nút giảm nhanh **-8%** hoặc nhập giá Flash Sale bằng giá niêm yết (hệ thống lập tức chặn lỗi ***"không được giảm 0%"***), chọn khung giờ nhanh **+6 giờ**, đặt số suất và bấm Lưu.
  2. Quay lại tab Khách hàng bấm F5 → sản phẩm vừa cấu hình hiện ngay trong khu vực Flash Sale kèm đồng hồ đếm ngược đồng bộ đúng khung giờ kết thúc.
- **Câu thoại ngắn cho giảng viên:**
  > *"Admin có thể điều phối Flash Sale trực tiếp bằng Flash Sale Studio: có tính % tiết kiệm theo thời gian thực, kiểm tra chéo với tồn kho hiện tại, chặn cấu hình giảm 0% và tự động đồng bộ khung giờ đóng/mở ra gian hàng."*
- **Cơ chế/logic đang chạy bên dưới:**
  - `FlashSaleService.configureFlashSale()` kiểm tra `flashPrice < regularPrice` và `endAt > startAt`, lưu xuống DB và gọi `catalogService.evictCache()`.

#### Bước B3: Xác nhận chuyển khoản & Duyệt đơn xuất kho tự động ACID (Điểm nhấn lớn nhất!)
- **Thao tác bấm trên màn hình:**
  1. Mở `/order/list/1` → thấy ngay đơn hàng mới tạo ở **Bước A5** ở trạng thái **`Chờ duyệt`** / **`Chờ xác nhận CK`**.
  2. **Lưu ý chốt chặn an toàn:** Chỉ vào nút Duyệt khi đơn VietQR chưa thanh toán — hệ thống khóa/cảnh báo để nhân viên không xuất hàng nhầm khi chưa nhận tiền.
  3. Bấm **Xác nhận đã nhận tiền** (`PAID`) → sau đó bấm **Duyệt & Xuất kho** (`APPROVED`).
  4. Mở ngay trang **Phiếu xuất kho** (`/goods-issue/list/1`) và **Tồn kho** (`/product-in-stock/list/1`) → chỉ cho thầy thấy hệ thống **đã tự động sinh phiếu xuất kho mã `XK-DH-...`**, tự động trừ đúng số lượng tồn kho và ghi dòng lịch sử biến động.
  5. Quay lại cửa sổ Khách hàng (F5 hoặc bấm Chuông Thông báo) → thấy chấm đỏ thông báo mới ***"Đã xuất Hóa đơn GTGT"*** và nút **Xem Hóa đơn GTGT** đã mở khóa!
- **Câu thoại ngắn cho giảng viên:**
  > *"Đây là điểm cốt lõi kết nối E-Commerce với Quản trị kho: chỉ với 1 cú bấm Duyệt đơn, hệ thống thực thi một transaction ACID duy nhất — tự sinh phiếu xuất kho, trừ tồn kho thực tế, ghi nhật ký lịch sử và đồng thời gửi thông báo mở khóa Hóa đơn GTGT cho khách hàng. Nếu bất kỳ sản phẩm nào trong đơn không đủ hàng, toàn bộ giao dịch sẽ tự rollback, không bao giờ xảy ra lệch kho."*
- **Cơ chế/logic đang chạy bên dưới:**
  - `OrderService.approveOrder()` chạy trong `@Transactional(rollbackFor = Exception.class)`: lặp qua từng `SalesOrderItem`, tạo `Invoice` loại xuất kho (`type=2`), gọi `InvoiceService.saveInvoice()` → `ProductinStockService.adjustStock()` (kiểm tra `newQty >= 0` và `evictCache()`) → ghi `History`.

#### Bước B4: Kiểm chứng Hủy đơn hoàn kho & Hoàn tất đơn cộng điểm VIP
- **Thao tác bấm trên màn hình:**
  1. Trên `/order/list/1`, chuyển đơn vừa duyệt qua **Đang giao** → **Hoàn thành** (`COMPLETED`).
  2. Quay lại cửa sổ Khách hàng `/my-orders` → chỉ vào **Thẻ Thành viên VIP** đã tự động cộng điểm thưởng từ đơn vừa hoàn thành (không cộng sớm khi đơn còn đang giao để tránh gian lận hủy đơn giữ điểm!).
  3. *(Nếu còn thời gian)* Bấm **Hủy đơn** trên 1 đơn đã duyệt khác để chứng minh kho tự động **cộng hoàn lại tồn kho** và hoàn lượt Voucher/Flash Sale.
- **Câu thoại ngắn cho giảng viên:**
  > *"Hệ thống kiểm soát chặt vòng đời tài chính: điểm thưởng và xét nâng hạng VIP chỉ được cộng khi đơn thực sự Hoàn thành; còn nếu hủy đơn đã xuất kho, hệ thống tự tạo bản ghi hoàn kho và trả lại lượt voucher."*
- **Cơ chế/logic đang chạy bên dưới:**
  - `MemberLoyaltyService` chỉ tính tổng chi tiêu & điểm tích lũy trên các đơn `COMPLETED`.
  - `OrderService.cancelOrder()` kiểm tra cờ `stockDeducted`, gọi `adjustStock(+qty)`, ghi `History` *"Hoàn kho hủy đơn"*, giảm `voucher.usedCount` và trả suất Flash Sale.

#### Bước B5: Nhập kho, Kiểm kê & Sinh Banner Voucher tự động
- **Thao tác bấm trên màn hình:**
  1. Mở **Kiểm kê kho** (`/stock-check/list/1`) hoặc **Phiếu nhập kho** (`/goods-receipt/list/1`) giới thiệu nhanh quy trình nhập hàng theo Nhà cung cấp và xuất báo cáo Excel.
  2. Mở **Quản lý Voucher** (`/voucher/list/1`) → bấm **Thêm mới** tạo nhanh 1 mã khuyến mãi bất kỳ (chọn theme màu) → chỉ cho thầy thấy hệ thống **tự động vẽ file ảnh Banner khuyến mãi** hiển thị ngay trên Gian hàng!
- **Câu thoại ngắn cho giảng viên:**
  > *"Khi bộ phận Marketing tạo mới một mã khuyến mãi, backend tự động dựng luôn banner đồ họa tương ứng theo chủ đề đã chọn và đẩy lên gian hàng, không cần thiết kế thủ công."*
- **Cơ chế/logic đang chạy bên dưới:**
  - `VoucherService.saveOrUpdate()` gọi `VoucherBannerGenerator.generateAndStoreBanner()` vẽ ảnh banner động và lưu URL vào DB.

#### Bước B6: Kiểm chứng Bảo mật & Phân quyền RBAC + Ràng buộc toàn vẹn dữ liệu
- **Thao tác bấm trên màn hình:**
  1. Mở **Quản lý Sản phẩm** (`/product-info/list/1`): thử bấm Xóa một máy đang còn tồn kho → hệ thống **chặn lại và cảnh báo** *"Không thể xóa sản phẩm khi kho vẫn còn X chiếc tồn"*.
  2. Mở **Quản lý Người dùng** (`/user/list/1`): thử bấm Xóa chính tài khoản `admin` đang đăng nhập → hệ thống **chặn tự xóa tài khoản quản trị gốc**.
  3. *(Tùy chọn 30 giây)* Đăng nhập tài khoản `manager` / `123456` rồi thử gõ trực tiếp URL `/role/list/1` → hệ thống lập tức chặn chuyển về trang `/access-denied`.
- **Câu thoại ngắn cho giảng viên:**
  > *"Cuối cùng là lớp bảo vệ an toàn dữ liệu: hệ thống không cho phép xóa danh mục đang có sản phẩm, không cho xóa sản phẩm vẫn còn hàng trong kho, không cho tự xóa tài khoản Admin, và chặn truy cập trái phép qua URL theo đúng ma trận phân quyền động RBAC."*
- **Cơ chế/logic đang chạy bên dưới:**
  - `ProductService.delete()` kiểm tra tồn kho (`ProductinStockDAO`) và danh sách sản phẩm thuộc danh mục trước khi soft-delete.
  - `UserController.userDelete()` kiểm tra `sessionUser.getId()` và username `admin`.
  - `SecurityFilter` đối chiếu `requestURI` với danh sách `Auth` được cấp cho `Role` của user trong DB.

---

## 4. Dự đoán Câu hỏi Phản biện của Giảng viên (Q&A)

### Câu 1: *"Làm sao hệ thống đảm bảo không bị âm kho hoặc lệch tồn khi nhiều khách cùng đặt hàng hoặc khi duyệt đơn có nhiều sản phẩm?"*
> **Gợi ý trả lời:**  
> Em xử lý theo 2 lớp:
> 1. **Tính toàn vẹn ACID trong giao dịch:** Hàm `OrderService.approveOrder()` được bọc `@Transactional(rollbackFor = Exception.class)`. Khi duyệt 1 đơn gồm 3 sản phẩm, từng dòng đi qua `InvoiceService.saveInvoice()` → `ProductinStockService.adjustStock()`. Nếu đến dòng thứ 3 kho không đủ (`currentQty + deltaQty < 0`), hệ thống ném `IllegalStateException` và Spring/Hibernate lập tức **rollback toàn bộ** — 2 phiếu xuất trước đó cũng bị hủy sạch, không bao giờ lệch kho.
> 2. **Chống bán lố Flash Sale (Concurrency):** Ở `FlashSaleService.claimFlashSaleStrict()`, em dùng khóa đồng bộ theo từng `productId` (`ConcurrentHashMap<Integer, Object> productLocks`) để tuần tự hóa các lượt bấm đồng thời vào suất cuối cùng, đồng thời kiểm tra chéo với tồn kho khả dụng trước khi trừ suất.

### Câu 2: *"Tại sao khách bấm mua Flash Sale lại chỉ giữ suất 15 phút mà không trừ kho luôn ngay lúc thêm vào giỏ?"*
> **Gợi ý trả lời:**  
> Nếu trừ tồn kho vật lý ngay lúc bỏ vào giỏ, đối thủ có thể mở hàng chục tài khoản bỏ hết hàng vào giỏ rồi không mua làm tê liệt cửa hàng. Vì vậy em tách rõ 2 tầng:
> - **Tầng suất ưu đãi (Flash Sale Hold):** Giữ mềm tối đa 15 phút trong `FlashSaleService` và có tác vụ `@Scheduled` tự quét thu hồi suất hết hạn mỗi phút.
> - **Tầng kho vật lý (`ProductInStock`):** Chỉ thực sự trừ kho và sinh Phiếu xuất kho (`Invoice`) khi nhân viên/Admin duyệt xuất đơn hàng (và đối với VietQR là sau khi đã kiểm tra tiền về). Cách này giống đúng quy trình của Thế Giới Di Động / CellphoneS.

### Câu 3: *"Hệ thống phân quyền (RBAC) được thiết kế như thế nào? Nếu nhân viên cố tình gõ thẳng URL của Admin trên thanh địa chỉ thì sao?"*
> **Gợi ý trả lời:**  
> Hệ thống không chỉ ẩn nút trên giao diện mà kiểm soát ở tầng Server bằng **Filter/Interceptor (`SecurityFilter`)** kết hợp mô hình 5 bảng chuẩn: `User` – `UserRole` – `Role` – `Auth` – `Menu`. Mỗi URL quản trị (kể cả URL thao tác ẩn như `/user/delete/{id}`, `/role/list`) đều được khai báo trong bảng `menu` và cấp quyền `permission = 1/0` theo vai trò trong bảng `auth`. Khi user `manager`, `staff` hay `customer` gõ thẳng URL vượt quyền, `SecurityFilter` chặn ngay trước khi vào Controller và chuyển hướng sang `/access-denied`.

### Câu 4: *"Tại sao điểm thưởng và hạng VIP lại không cộng ngay khi khách vừa đặt hàng hoặc vừa chuyển khoản?"*
> **Gợi ý trả lời:**  
> Nếu cộng điểm ngay khi đặt hàng (`PENDING`) hoặc đang giao (`SHIPPING`), khách có thể lợi dụng đặt đơn lớn lấy hạng Kim Cương rồi dùng ưu đãi đó mua đơn khác sau đó hủy đơn đầu tiên. Do đó trong `MemberLoyaltyService`, em ràng buộc chỉ tính doanh số xét hạng và cộng điểm thưởng đối với các đơn đã ở trạng thái **Hoàn thành (`COMPLETED`)**. Tương tự, đơn **COD** chỉ cho phép đánh dấu `Đã thanh toán` sau khi đơn đã giao thành công (`COMPLETED`), tránh nghịch lý dữ liệu.

### Câu 5: *"Cơ chế quét mã vạch và QR Bảo hành hoạt động thế nào? Khách lạ quét mã đơn của người khác có bị lộ thông tin cá nhân không?"*
> **Gợi ý trả lời:**  
> Em tự viết bộ mã hóa **Code 128B/C chuẩn ISO/IEC 15417** thuần Java trong `OrderDocumentService` để vẽ chính xác từng vạch đen–trắng từ mã đơn hàng (máy quét USB và camera đọc được trực tiếp), kèm thêm **QR Code chứa token ký số xác thực** riêng cho từng đơn.
> Về bảo mật thông tin khách hàng (`ServiceTicketService.lookupWarrantySmart`):
> - Nếu là **chủ đơn đang đăng nhập**, **nhân viên kỹ thuật**, hoặc **quét trực tiếp QR có token ký số trên phiếu gốc** → mở thẳng kết quả bảo hành.
> - Nếu là **khách vãng lai** chỉ nhập hoặc quét mã vạch mã đơn thuần túy → hệ thống **bắt buộc nhập đúng Số điện thoại đặt mua** mới cho xem thông tin, tránh bị dò mã đơn lộ dữ liệu khách hàng.

### Câu 6: *"Hệ thống xử lý hiệu năng và tính nhất quán dữ liệu (Cache) như thế nào khi danh mục gian hàng nhiều người truy cập?"*
> **Gợi ý trả lời:**  
> Ở môi trường production (`application-prod.properties`), `ShopCatalogService` áp dụng bộ nhớ đệm **TTL Cache** (60 giây) để tránh mỗi lượt mở trang chủ đều phải join nhiều bảng (`ProductInfo`, `ProductInStock`, `ProductReview`) gây nghẽn HikariCP. Để không bị hiển thị giá hoặc tồn kho cũ (stale data), em gắn cơ chế **Event-driven Cache Eviction**: mọi thao tác ghi làm thay đổi giá, danh mục, tồn kho hay đơn hàng (`ProductService`, `ProductinStockService`, `OrderService`, `FlashSaleService`) đều tự động gọi `catalogService.evictCache()` ngay lập tức.

### Câu 7: *"Nếu không có kết nối API ngoài (Gemini AI, Gmail SMTP hoặc cổng Webhook ngân hàng) thì hệ thống có bị lỗi crash khi chạy offline không?"*
> **Gợi ý trả lời:**  
> Không ạ. Toàn bộ tích hợp ngoài đều được thiết kế theo mẫu **Graceful Degradation (suy giảm an toàn)**:
> - **AI Tư vấn & Quản trị kho:** Khi có `GEMINI_API_KEY` sẽ gọi Gemini kết hợp ngữ cảnh dữ liệu kho thật (RAG); khi chạy offline sẽ tự chuyển mượt sang bộ suy luận Rule-based truy vấn trực tiếp MySQL để tư vấn giá, cấu hình, tồn kho và dự báo nhập hàng.
> - **Gmail SMTP & VietQR Webhook:** Khi cấu hình App Password Gmail, hệ thống gửi email HTML hóa đơn thật; khi chưa cấu hình, hệ thống trả về phản hồi mô phỏng an toàn cho buổi demo mà không ném ngoại lệ 500.
> - Toàn bộ luồng nghiệp vụ chính đều được phủ bởi **27 kịch bản Unit Test tự động** (JUnit 5 + Mockito) và kiểm tra render đầy đủ các template Thymeleaf trước khi triển khai.
