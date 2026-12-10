

CREATE DATABASE IF NOT EXISTS inventory
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE inventory;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;


DROP TABLE IF EXISTS service_ticket;
DROP TABLE IF EXISTS product_review;
DROP TABLE IF EXISTS sales_order_item;
DROP TABLE IF EXISTS sales_order;
DROP TABLE IF EXISTS voucher;
DROP TABLE IF EXISTS history;
DROP TABLE IF EXISTS stock_check;
DROP TABLE IF EXISTS invoice;
DROP TABLE IF EXISTS product_in_stock;
DROP TABLE IF EXISTS product_info;
DROP TABLE IF EXISTS supplier;
DROP TABLE IF EXISTS category;
DROP TABLE IF EXISTS auth;
DROP TABLE IF EXISTS menu;
DROP TABLE IF EXISTS user_role;
DROP TABLE IF EXISTS `user`;
DROP TABLE IF EXISTS role;

CREATE TABLE role (
  id INT NOT NULL AUTO_INCREMENT,
  role_name VARCHAR(50) NOT NULL,
  description VARCHAR(100) NOT NULL,
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `user` (
  ID INT NOT NULL AUTO_INCREMENT,
  USER_NAME VARCHAR(50) NOT NULL,
  PASSWORD VARCHAR(100) NOT NULL,
  EMAIL VARCHAR(100) NULL,
  NAME VARCHAR(100) NOT NULL,
  ACTIVE_FLAG INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (ID),
  UNIQUE KEY uk_user_username (USER_NAME)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE user_role (
  ID INT NOT NULL AUTO_INCREMENT,
  user_id INT NOT NULL,
  role_id INT NOT NULL,
  ACTIVE_FLAG INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (ID),
  KEY idx_ur_user (user_id),
  KEY idx_ur_role (role_id),
  CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES `user` (ID),
  CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES role (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE menu (
  id INT NOT NULL AUTO_INCREMENT,
  parent_id INT NOT NULL,
  url VARCHAR(100) NOT NULL,
  name VARCHAR(100) NOT NULL,
  order_index INT NOT NULL,
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE auth (
  id INT NOT NULL AUTO_INCREMENT,
  role_id INT NOT NULL,
  menu_id INT NOT NULL,
  permission INT NOT NULL DEFAULT 1,
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_auth_role (role_id),
  KEY idx_auth_menu (menu_id),
  CONSTRAINT fk_auth_role FOREIGN KEY (role_id) REFERENCES role (id),
  CONSTRAINT fk_auth_menu FOREIGN KEY (menu_id) REFERENCES menu (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE category (
  id INT NOT NULL AUTO_INCREMENT,
  name VARCHAR(100) NOT NULL,
  code VARCHAR(50) NOT NULL,
  description LONGTEXT NULL,
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_category_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE supplier (
  id INT NOT NULL AUTO_INCREMENT,
  code VARCHAR(50) NOT NULL,
  name VARCHAR(150) NOT NULL,
  phone VARCHAR(30) NULL,
  email VARCHAR(120) NULL,
  address VARCHAR(255) NULL,
  tax_code VARCHAR(50) NULL,
  contact_person VARCHAR(100) NULL,
  notes LONGTEXT NULL,
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_supplier_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE product_info (
  id INT NOT NULL AUTO_INCREMENT,
  cate_id INT NOT NULL,
  name VARCHAR(100) NOT NULL,
  code VARCHAR(50) NOT NULL,
  description LONGTEXT NULL,
  img_url VARCHAR(200) NOT NULL,
  gallery_urls LONGTEXT NULL,
  min_stock INT NULL DEFAULT 10,
  sell_price DECIMAL(15,2) NULL,
  warranty_months INT NULL DEFAULT 12,
  flash_sale_active INT NULL DEFAULT 0,
  flash_sale_price DECIMAL(15,2) NULL,
  flash_sale_qty INT NULL DEFAULT 0,
  flash_sale_sold INT NULL DEFAULT 0,
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_product_code (code),
  KEY idx_product_cate (cate_id),
  CONSTRAINT fk_product_cate FOREIGN KEY (cate_id) REFERENCES category (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE product_in_stock (
  id INT NOT NULL AUTO_INCREMENT,
  product_id INT NOT NULL,
  qty INT NOT NULL,
  price DECIMAL(15,2) NOT NULL,
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_stock_product (product_id),
  CONSTRAINT fk_stock_product FOREIGN KEY (product_id) REFERENCES product_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE invoice (
  id INT NOT NULL AUTO_INCREMENT,
  code VARCHAR(50) NOT NULL,
  type INT NOT NULL COMMENT '1: Nhap kho, 2: Xuat kho',
  qty INT NOT NULL,
  price DECIMAL(15,2) NOT NULL,
  product_id INT NOT NULL,
  supplier_id INT NULL,
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_invoice_code (code),
  KEY idx_invoice_product (product_id),
  KEY idx_invoice_supplier (supplier_id),
  CONSTRAINT fk_invoice_product FOREIGN KEY (product_id) REFERENCES product_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE stock_check (
  id INT NOT NULL AUTO_INCREMENT,
  code VARCHAR(50) NOT NULL,
  product_id INT NOT NULL,
  system_qty INT NOT NULL,
  actual_qty INT NOT NULL,
  difference_qty INT NOT NULL,
  reason VARCHAR(255) NULL,
  checked_by VARCHAR(100) NULL,
  check_date DATETIME(6) NOT NULL,
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_stock_check_code (code),
  KEY idx_sc_product (product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE history (
  id INT NOT NULL AUTO_INCREMENT,
  action_name VARCHAR(100) NOT NULL,
  type INT NOT NULL COMMENT '1: Nhap/Tang, 2: Xuat/Giam',
  qty INT NOT NULL,
  product_id INT NOT NULL,
  price DECIMAL(15,2) NOT NULL,
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_history_product (product_id),
  CONSTRAINT fk_history_product FOREIGN KEY (product_id) REFERENCES product_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

SET FOREIGN_KEY_CHECKS = 1;

-- ----------------------------------------------------------------------------
-- 2. VAI TRÒ (ROLE) & NGƯỜI DÙNG (USER) — Mật khẩu đều là: 123456 (BCrypt)
-- ----------------------------------------------------------------------------
INSERT INTO role (id, role_name, description, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
(1, 'ADMIN',    'Quản trị viên toàn hệ thống',                       1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(2, 'MANAGER',  'Quản lý kho - duyệt nhập xuất, kiểm kê, nhà cung cấp', 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(3, 'STAFF',    'Nhân viên kho - lập phiếu nhập xuất và kiểm kê',    1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(4, 'CUSTOMER', 'Khách hàng mua sắm trực tuyến & theo dõi bảo hành', 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW());

INSERT INTO `user` (ID, USER_NAME, PASSWORD, EMAIL, NAME, ACTIVE_FLAG, CREATE_DATE, UPDATE_DATE) VALUES
(1, 'admin',    '$2a$10$7EfTUuOVrbtyn7DaUviNyevQW/1KYcVOmJv.cFz3GyN5J6ik5FFX2', 'admin@inventorypro.vn',    'Nguyễn Minh Quân', 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(2, 'manager',  '$2a$10$4WVvYgvdd.7dQ0OzRatj.eYooxZCvXt119wqTUOjJGA9j3Vu291Oy', 'manager@inventorypro.vn',  'Trần Thu Hà',      1, DATE_SUB(NOW(), INTERVAL 5 MONTH), NOW()),
(3, 'staff',    '$2a$10$iJcNjlsmbrZ5.QoE3AJ9J.Y8..KrDzu6pGtaptm701nhYZ7Ja0qtO', 'staff@inventorypro.vn',    'Lê Hoàng Nam',     1, DATE_SUB(NOW(), INTERVAL 4 MONTH), NOW()),
(4, 'customer', '$2a$10$7EfTUuOVrbtyn7DaUviNyevQW/1KYcVOmJv.cFz3GyN5J6ik5FFX2', 'customer@inventorypro.vn', 'Phạm Minh Anh',    1, DATE_SUB(NOW(), INTERVAL 3 MONTH), NOW());

INSERT INTO user_role (ID, user_id, role_id, ACTIVE_FLAG, CREATE_DATE, UPDATE_DATE) VALUES
(1, 1, 1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(2, 2, 2, 1, DATE_SUB(NOW(), INTERVAL 5 MONTH), NOW()),
(3, 3, 3, 1, DATE_SUB(NOW(), INTERVAL 4 MONTH), NOW()),
(4, 4, 4, 1, DATE_SUB(NOW(), INTERVAL 3 MONTH), NOW());

-- ----------------------------------------------------------------------------
-- 3. CÂY MENU & PHÂN QUYỀN ĐỘNG (MENU & AUTH)
--   - id 1..3:   Nhóm thư mục cha trên Sidebar (parent_id = 0, url = '#')
--   - id 4..15:  Các chức năng hiển thị trên Sidebar (order_index > 0)
--   - id 16..56: Các URL thao tác CRUD ẩn khỏi Sidebar (order_index = -1)
-- ----------------------------------------------------------------------------
INSERT INTO menu (id, parent_id, url, name, order_index, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
-- Nhóm cha (Sidebar folders)
(1,  0, '#',                      'Quản lý Hàng hóa',    1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(2,  0, '#',                      'Nghiệp vụ Kho',       2, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(3,  0, '#',                      'Quản trị Hệ thống',   3, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),

-- Menu con hiển thị trên Sidebar
(4,  1, '/category/list',         'Danh mục sản phẩm',   1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(5,  1, '/product-info/list',     'Danh sách sản phẩm',  2, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(6,  1, '/supplier/list',         'Nhà cung cấp',        3, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),

(7,  2, '/goods-receipt/list',    'Phiếu nhập kho',      1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(8,  2, '/goods-issue/list',      'Phiếu xuất kho',      2, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(9,  2, '/product-in-stock/list', 'Tồn kho hiện tại',    3, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(10, 2, '/stock-check/list',      'Kiểm kê kho',         4, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(11, 2, '/stock-alert/list',      'Cảnh báo tồn kho',    5, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(12, 2, '/history/list',          'Lịch sử xuất nhập',   6, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),

(13, 3, '/user/list',             'Quản lý tài khoản',   1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(14, 3, '/role/list',             'Quản lý vai trò',     2, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(15, 3, '/menu/list',             'Phân quyền menu',     3, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),

-- Các URL thao tác CRUD (order_index = -1 để không hiện trên Sidebar nhưng vẫn kiểm quyền qua FilterSystem)
(16, 4,  '/category/add',         'Thêm danh mục',         -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(17, 4,  '/category/edit',        'Sửa danh mục',          -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(18, 4,  '/category/view',        'Xem danh mục',          -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(19, 4,  '/category/save',        'Lưu danh mục',          -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(20, 4,  '/category/delete',      'Xóa danh mục',          -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),

(21, 5,  '/product-info/add',     'Thêm sản phẩm',         -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(22, 5,  '/product-info/edit',    'Sửa sản phẩm',          -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(23, 5,  '/product-info/view',    'Xem sản phẩm',          -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(24, 5,  '/product-info/save',    'Lưu sản phẩm',          -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(25, 5,  '/product-info/delete',  'Xóa sản phẩm',          -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),

(26, 6,  '/supplier/add',         'Thêm nhà cung cấp',     -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(27, 6,  '/supplier/edit',        'Sửa nhà cung cấp',      -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(28, 6,  '/supplier/view',        'Xem nhà cung cấp',      -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(29, 6,  '/supplier/save',        'Lưu nhà cung cấp',      -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(30, 6,  '/supplier/delete',      'Xóa nhà cung cấp',      -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),

(31, 7,  '/goods-receipt/add',    'Tạo phiếu nhập',        -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(32, 7,  '/goods-receipt/edit',   'Sửa phiếu nhập',        -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(33, 7,  '/goods-receipt/view',   'Xem phiếu nhập',        -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(34, 7,  '/goods-receipt/save',   'Lưu phiếu nhập',        -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(35, 7,  '/goods-receipt/delete', 'Xóa phiếu nhập',        -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(36, 7,  '/goods-receipt/export', 'Xuất Excel nhập kho',   -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),

(37, 8,  '/goods-issue/add',      'Tạo phiếu xuất',        -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(38, 8,  '/goods-issue/edit',     'Sửa phiếu xuất',        -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(39, 8,  '/goods-issue/view',     'Xem phiếu xuất',        -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(40, 8,  '/goods-issue/save',     'Lưu phiếu xuất',        -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(41, 8,  '/goods-issue/delete',   'Xóa phiếu xuất',        -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(42, 8,  '/goods-issue/export',   'Xuất Excel xuất kho',   -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),

(43, 10, '/stock-check/add',      'Tạo phiếu kiểm kê',     -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(44, 10, '/stock-check/view',     'Xem phiếu kiểm kê',     -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(45, 10, '/stock-check/save',     'Lưu phiếu kiểm kê',     -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),

(46, 13, '/user/add',             'Thêm tài khoản',        -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(47, 13, '/user/edit',            'Sửa tài khoản',         -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(48, 13, '/user/view',            'Xem tài khoản',         -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(49, 13, '/user/save',            'Lưu tài khoản',         -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(50, 13, '/user/delete',          'Xóa tài khoản',         -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),

(51, 14, '/role/add',             'Thêm vai trò',          -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(52, 14, '/role/edit',            'Sửa vai trò',           -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(53, 14, '/role/view',            'Xem vai trò',           -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(54, 14, '/role/save',            'Lưu vai trò',           -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(55, 14, '/role/delete',          'Xóa vai trò',           -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),

(56, 15, '/menu/change-status',   'Bật/tắt menu',          -1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW());

-- Cấp toàn bộ 56 quyền cho ADMIN (role_id = 1)
INSERT INTO auth (role_id, menu_id, permission, active_flag, CREATE_DATE, UPDATE_DATE)
SELECT 1, m.id, 1, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()
FROM menu m;

-- Cấp quyền cho MANAGER (role_id = 2): Toàn quyền Hàng hóa + Kho + Xem User; không có Role & Menu
INSERT INTO auth (role_id, menu_id, permission, active_flag, CREATE_DATE, UPDATE_DATE)
SELECT 2, m.id,
       CASE
         WHEN m.id IN (1,2,3, 4,5,6, 7,8,9,10,11,12, 13, 16,17,18,19,20, 21,22,23,24,25, 26,27,28,29,30, 31,32,33,34,35,36, 37,38,39,40,41,42, 43,44,45, 48) THEN 1
         ELSE 0
       END,
       1, DATE_SUB(NOW(), INTERVAL 5 MONTH), NOW()
FROM menu m;

-- Cấp quyền cho STAFF (role_id = 3): Xem Hàng hóa/NCC + Thao tác Nhập/Xuất/Tồn/Kiểm kê/Cảnh báo/Lịch sử; không vào Quản trị Hệ thống
INSERT INTO auth (role_id, menu_id, permission, active_flag, CREATE_DATE, UPDATE_DATE)
SELECT 3, m.id,
       CASE
         WHEN m.id IN (1,2, 4,5,6, 7,8,9,10,11,12, 18,23,28, 31,32,33,34,36, 37,38,39,40,42, 43,44,45) THEN 1
         ELSE 0
       END,
       1, DATE_SUB(NOW(), INTERVAL 4 MONTH), NOW()
FROM menu m;

-- ----------------------------------------------------------------------------
-- 4. DANH MỤC SẢN PHẨM (CATEGORY) & NHÀ CUNG CẤP (SUPPLIER)
-- ----------------------------------------------------------------------------
INSERT INTO category (id, code, name, description, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
(1, 'CAT-IPHONE',  'iPhone',         'Các dòng điện thoại iPhone chính hãng VN/A phân phối tại kho',    1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(2, 'CAT-IPAD',    'iPad',           'Máy tính bảng Apple iPad Pro, iPad Air chính hãng nguyên seal',   1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(3, 'CAT-MACBOOK', 'MacBook',        'Máy tính xách tay Apple MacBook Air & MacBook Pro chip Apple M',  1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(4, 'CAT-ACC',     'Phụ kiện Apple', 'Củ sạc nhanh USB-C, ốp lưng MagSafe và phụ kiện chính hãng Apple',1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW());

INSERT INTO supplier (id, code, name, phone, email, address, tax_code, contact_person, notes, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
(1, 'NCC-SYNNEX', 'FPT Synnex Việt Nam',            '028 7300 6666', 'sales@synnexfpt.com',        'Tầng 8, Tòa nhà FPT, Quận 7, TP. Hồ Chí Minh', '0101248141', 'Phạm Quốc Bảo',  'Nhà phân phối ủy quyền chính thức iPhone & MacBook VN/A', 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(2, 'NCC-DGW',    'Công ty CP Thế Giới Số (DGW)',   '028 3929 0059', 'b2b@digiworld.com.vn',       '195-197 Nguyễn Thái Bình, Quận 1, TP. HCM',    '0302861742', 'Nguyễn Lan Anh', 'Chuyên phân phối iPad Pro, iPad Air và phụ kiện Apple',   1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(3, 'NCC-VIETTEL','Viettel Distribution (VTD)',      '024 6266 0198', 'kho.apple@viettelimex.vn',   'Số 1 Giang Văn Minh, Ba Đình, Hà Nội',         '0100109106', 'Đặng Hữu Thắng', 'Cung ứng nhanh các mã iPhone 16 series khu vực miền Bắc', 1, DATE_SUB(NOW(), INTERVAL 5 MONTH), NOW()),
(4, 'NCC-PETRO',  'Petrosetco Distribution (PSD)',  '028 3911 5578', 'contact@psd.com.vn',         'Phòng 207, 1-5 Lê Duẩn, Quận 1, TP. HCM',      '0305482862', 'Lê Thị Mỹ Linh', 'Đối tác nhập phụ kiện MagSafe & củ sạc Apple chính hãng', 1, DATE_SUB(NOW(), INTERVAL 4 MONTH), NOW());

-- ----------------------------------------------------------------------------
-- 5. DANH SÁCH 25 SẢN PHẨM APPLE CHÍNH HÃNG (từ iPhone 8 -> iPhone 18 Pro Max,
--    iPad Air/Pro, MacBook Air/Pro & Phụ kiện) — Mỗi sản phẩm 4–5 ảnh studio chuẩn
-- ----------------------------------------------------------------------------
INSERT INTO product_info (id, cate_id, code, name, description, img_url, gallery_urls, min_stock, sell_price, warranty_months, flash_sale_active, flash_sale_price, flash_sale_qty, flash_sale_sold, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
(1,  1, 'IP16PM-256-DT',  'iPhone 16 Pro Max 256GB Titan Sa Mạc',                'Flagship cao cấp với khung viền Titan Cấp 5 màu Titan Sa Mạc, chip Apple A18 Pro 3nm và camera 48MP Fusion + Tele 5x.\n- Màn hình: 6.9 inch Super Retina XDR OLED 120Hz ProMotion\n- Chip xử lý: Apple A18 Pro 3nm, RAM 8GB\n- Bộ nhớ: 256GB NVMe\n- Pin & Sạc: Xem video 33 giờ, USB-C 10Gb/s, MagSafe 25W\n- Bảo hành: Chính hãng VN/A 12 tháng', '/assets/img/products/iphone-16-pro-max-1.jpg', '/assets/img/products/iphone-16-pro-max-2.jpg\n/assets/img/products/iphone-16-pro-max-3.jpg\n/assets/img/products/iphone-16-pro-max-4.jpg\n/assets/img/products/iphone-16-pro-max-5.jpg', 10, 32990000.00, 12, 1, 30990000.00, 8, 2, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(2,  1, 'IP16P-128-NT',   'iPhone 16 Pro 128GB Titan Tự Nhiên',                  'Sức mạnh dòng Pro trong thân máy gọn gàng 6.3 inch Titan Tự Nhiên, chip A18 Pro và camera Tele 5x.\n- Màn hình: 6.3 inch Super Retina XDR 120Hz ProMotion\n- Chip xử lý: Apple A18 Pro 3nm, RAM 8GB\n- Bộ nhớ: 128GB\n- Camera: 48MP Fusion + 48MP Ultra Wide + Tele 5x\n- Bảo hành: Chính hãng VN/A 12 tháng', '/assets/img/products/iphone-16-pro-1.jpg', '/assets/img/products/iphone-16-pro-2.jpg\n/assets/img/products/iphone-16-pro-3.jpg\n/assets/img/products/iphone-16-pro-4.jpg', 10, 26990000.00, 12, 1, 25490000.00, 6, 2, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(3,  1, 'IP16-128-UL',    'iPhone 16 128GB Xanh Lưu Ly',                         'Mặt lưng kính pha màu Xanh Lưu Ly trẻ trung, chip Apple A18 3nm, nút Action Button và Camera Control.\n- Màn hình: 6.1 inch Super Retina XDR OLED, Dynamic Island\n- Chip xử lý: Apple A18 3nm, RAM 8GB\n- Camera: Cụm dọc 48MP Fusion + 12MP Macro\n- Bảo hành: Chính hãng VN/A 12 tháng', '/assets/img/products/iphone-16-blue-1.jpg', '/assets/img/products/iphone-16-blue-2.jpg\n/assets/img/products/iphone-16-blue-3.jpg\n/assets/img/products/iphone-16-blue-4.jpg', 10, 21490000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(4,  1, 'IP15PM-256-BT',  'iPhone 15 Pro Max 256GB Titan Xanh',                  'Mẫu flagship khung Titan Xanh biểu tượng siêu nhẹ, chip A17 Pro 3nm và camera zoom quang 5x.\n- Màn hình: 6.7 inch Super Retina XDR 120Hz\n- Chip xử lý: Apple A17 Pro 3nm, RAM 8GB\n- Bộ nhớ: 256GB\n- Bảo hành: Chính hãng VN/A 12 tháng', '/assets/img/products/iphone-15-pro-max-1.jpg', '/assets/img/products/iphone-15-pro-max-2.jpg\n/assets/img/products/iphone-15-pro-max-3.jpg\n/assets/img/products/iphone-15-pro-max-4.jpg', 8, 27990000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(5,  1, 'IP15-128-PK',    'iPhone 15 128GB Hồng Pastel',                         'Thiết kế kính nhám Hồng Pastel nhẹ nhàng, Dynamic Island, camera 48MP và cổng sạc USB-C.\n- Màn hình: 6.1 inch Super Retina XDR OLED 2000 nit\n- Chip xử lý: Apple A16 Bionic, RAM 6GB\n- Bộ nhớ: 128GB\n- Bảo hành: Chính hãng VN/A 12 tháng', '/assets/img/products/iphone-15-pink-1.jpg', '/assets/img/products/iphone-15-pink-2.jpg\n/assets/img/products/iphone-15-pink-3.jpg\n/assets/img/products/iphone-15-pink-4.jpg\n/assets/img/products/iphone-15-pink-5.jpg', 8, 18990000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(6,  2, 'IPAD-PRO-M4',    'iPad Pro M4 11 inch Wi-Fi 256GB Đen Không Gian',      'Máy tính bảng siêu mỏng 5.3mm với màn hình Tandem OLED Ultra Retina XDR và chip Apple M4.\n- Màn hình: 11 inch Tandem OLED 120Hz ProMotion\n- Chip xử lý: Apple M4, RAM 8GB, SSD 256GB\n- Kết nối: Thunderbolt / USB 4, hỗ trợ Apple Pencil Pro\n- Bảo hành: Chính hãng Apple 12 tháng', '/assets/img/products/ipad-pro-m4-1.jpg', '/assets/img/products/ipad-pro-m4-2.jpg\n/assets/img/products/ipad-pro-m4-3.jpg\n/assets/img/products/ipad-pro-m4-4.jpg', 6, 28490000.00, 12, 1, 26990000.00, 5, 1, 1, DATE_SUB(NOW(), INTERVAL 5 MONTH), NOW()),
(7,  2, 'IPAD-AIR-M2',    'iPad Air M2 11 inch Wi-Fi 128GB Ánh Sao',             'Chiếc iPad quốc dân chip Apple M2 cho học tập và sáng tạo, màu Ánh Sao thanh lịch.\n- Màn hình: 11 inch Liquid Retina P3 True Tone\n- Chip xử lý: Apple M2, RAM 8GB, bộ nhớ 128GB\n- Camera trước ngang 12MP Center Stage\n- Bảo hành: Chính hãng Apple 12 tháng', '/assets/img/products/ipad-air-m2-1.jpg', '/assets/img/products/ipad-air-m2-2.jpg\n/assets/img/products/ipad-air-m2-3.jpg\n/assets/img/products/ipad-air-m2-4.jpg', 6, 16490000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 5 MONTH), NOW()),
(8,  3, 'MBA-M3-13',      'MacBook Air M3 13 inch 16GB/256GB Đêm Xanh Thẳm',     'Laptop mỏng nhẹ số 1 cho lập trình viên & văn phòng: chip M3 3nm, 16GB RAM chuẩn, pin 18 giờ.\n- Màn hình: 13.6 inch Liquid Retina 1 tỷ màu\n- Chip xử lý: Apple M3 (8-core CPU, 8-core GPU)\n- RAM & SSD: 16GB Unified / 256GB SSD\n- Bảo hành: Chính hãng Apple SA/A 12 tháng', '/assets/img/products/macbook-air-m3-1.jpg', '/assets/img/products/macbook-air-m3-2.jpg\n/assets/img/products/macbook-air-m3-3.jpg\n/assets/img/products/macbook-air-m3-4.jpg', 5, 27990000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 5 MONTH), NOW()),
(9,  4, 'CHG-20W-USBC',   'Củ sạc nhanh Apple USB-C 20W Chính Hãng',             'Bộ tiếp hợp nguồn USB-C 20W PD chính hãng Apple, sạc nhanh 50% trong 30 phút và bảo vệ tuổi thọ pin.\n- Công suất: 20W USB-C Power Delivery\n- Tương thích: iPhone 8 – iPhone 18 Pro Max, iPad & MagSafe\n- Bảo hành: Đổi mới điện tử 6 tháng', '/assets/img/products/apple-charger-20w-1.jpg', '/assets/img/products/apple-charger-20w-2.jpg\n/assets/img/products/apple-charger-20w-3.jpg\n/assets/img/products/apple-charger-20w-4.jpg', 20, 490000.00, 6, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 6 MONTH), NOW()),
(10, 4, 'CASE-MS-16PM',   'Ốp lưng Silicone MagSafe Chính Hãng Apple',           'Chất liệu silicone cao cấp mềm mịn, lót Microfiber chống trầy và vòng nam châm MagSafe chuẩn Apple.\n- Hỗ trợ nút Camera Control sapphire cảm ứng\n- Hít chắc sạc không dây MagSafe 25W\n- Bảo hành: Chính hãng Apple 6 tháng', '/assets/img/products/magsafe-case-16pm-1.jpg', '/assets/img/products/magsafe-case-16pm-2.jpg\n/assets/img/products/magsafe-case-16pm-3.jpg\n/assets/img/products/magsafe-case-16pm-4.jpg', 15, 1290000.00, 6, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 4 MONTH), NOW()),
(11, 1, 'IP08-64-GD',     'iPhone 8 64GB Vàng Gold Chính Hãng',                  'Thiết kế kính Vàng Gold kinh điển nhỏ gọn dễ cầm một tay, nút Home Touch ID siêu nhạy và sạc không dây Qi.\n- Màn hình: 4.7 inch Retina HD True Tone\n- Chip xử lý: Apple A11 Bionic, bộ nhớ 64GB\n- Camera: 12MP OIS quay 4K 60fps\n- Bảo hành: Điện tử 12 tháng', '/assets/img/products/iphone-8-1.jpg', '/assets/img/products/iphone-8-2.jpg\n/assets/img/products/iphone-8-3.jpg\n/assets/img/products/iphone-8-4.jpg', 6, 4290000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 4 MONTH), NOW()),
(12, 1, 'IP11-128-PR',    'iPhone 11 128GB Tím Pastel VN/A',                     'iPhone quốc dân màu Tím Pastel trẻ trung, camera kép góc siêu rộng chụp đêm Night Mode và Face ID nhanh.\n- Màn hình: 6.1 inch Liquid Retina IPS\n- Chip xử lý: Apple A13 Bionic, bộ nhớ 128GB\n- Camera: Kép 12MP (Chính + Ultra Wide)\n- Bảo hành: Chính hãng VN/A 12 tháng', '/assets/img/products/iphone-11-1.jpg', '/assets/img/products/iphone-11-2.jpg\n/assets/img/products/iphone-11-3.jpg\n/assets/img/products/iphone-11-4.jpg', 8, 8490000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 4 MONTH), NOW()),
(13, 1, 'IP12-128-BL',    'iPhone 12 128GB Xanh Dương VN/A',                     'Thiết kế viền vuông vức hiện đại, màn hình OLED Super Retina XDR, 5G tốc độ cao và sạc MagSafe.\n- Màn hình: 6.1 inch Super Retina XDR OLED, Ceramic Shield\n- Chip xử lý: Apple A14 Bionic 5nm, bộ nhớ 128GB\n- Kết nối: 5G, MagSafe 15W, kháng nước IP68\n- Bảo hành: Chính hãng VN/A 12 tháng', '/assets/img/products/iphone-12-1.jpg', '/assets/img/products/iphone-12-2.jpg\n/assets/img/products/iphone-12-3.jpg\n/assets/img/products/iphone-12-4.jpg', 8, 10990000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 4 MONTH), NOW()),
(14, 1, 'IP13-128-MN',    'iPhone 13 128GB Đêm Xanh Thẳm VN/A',                  'Mẫu iPhone bán chạy phân khúc tầm trung: camera đặt chéo Sensor-Shift, quay Cinematic Mode và pin bền bỉ.\n- Màn hình: 6.1 inch Super Retina XDR OLED 1200 nit\n- Chip xử lý: Apple A15 Bionic 5nm, bộ nhớ 128GB\n- Pin: Xem video đến 19 giờ, hỗ trợ MagSafe\n- Bảo hành: Chính hãng VN/A 12 tháng', '/assets/img/products/iphone-13-1.jpg', '/assets/img/products/iphone-13-2.jpg\n/assets/img/products/iphone-13-3.jpg\n/assets/img/products/iphone-13-4.jpg', 8, 13490000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 3 MONTH), NOW()),
(15, 1, 'IP14-128-SL',    'iPhone 14 128GB Ánh Sao VN/A',                        'Nâng cấp RAM 6GB, GPU 5 nhân, chụp thiếu sáng Photonic Engine và chống rung Action Mode siêu mượt.\n- Màn hình: 6.1 inch Super Retina XDR OLED\n- Chip xử lý: Apple A15 Bionic 5-core GPU, RAM 6GB\n- Bộ nhớ: 128GB, phát hiện va chạm Crash Detection\n- Bảo hành: Chính hãng VN/A 12 tháng', '/assets/img/products/iphone-14-1.jpg', '/assets/img/products/iphone-14-2.jpg\n/assets/img/products/iphone-14-3.jpg\n/assets/img/products/iphone-14-4.jpg', 8, 15990000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 3 MONTH), NOW()),
(16, 1, 'IP16PM-512-DT',  'iPhone 16 Pro Max 512GB Titan Sa Mạc',                'Phiên bản dung lượng lớn 512GB cho nhà sáng tạo nội dung quay ProRes 4K 120fps và chụp ảnh ProRAW 48MP.\n- Màn hình: 6.9 inch Super Retina XDR OLED 120Hz\n- Chip xử lý: Apple A18 Pro 3nm, RAM 8GB, bộ nhớ 512GB\n- Camera: 48MP Fusion + 48MP Ultra Wide + Tele 5x\n- Bảo hành: Chính hãng VN/A 12 tháng', '/assets/img/products/iphone-16-pro-max-2.jpg', '/assets/img/products/iphone-16-pro-max-1.jpg\n/assets/img/products/iphone-16-pro-max-3.jpg\n/assets/img/products/iphone-16-pro-max-4.jpg\n/assets/img/products/iphone-16-pro-max-5.jpg', 6, 37990000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 3 MONTH), NOW()),
(17, 1, 'IP17-AIR-256',   'iPhone 17 Air 256GB Titan Xanh Băng VN/A',            'Chiếc iPhone mỏng nhẹ đột phá với khung hợp kim Titan – Nhôm màu Xanh Băng, màn hình 120Hz và chip A19.\n- Màn hình: 6.6 inch Super Retina XDR ProMotion 120Hz\n- Chip xử lý: Apple A19 3nm, RAM 12GB, bộ nhớ 256GB\n- Camera: 48MP Fusion + Selfie 24MP sắc nét\n- Bảo hành: Chính hãng VN/A 12 tháng', '/assets/img/products/iphone-17-air-1.jpg', '/assets/img/products/iphone-17-air-2.jpg\n/assets/img/products/iphone-17-air-3.jpg\n/assets/img/products/iphone-17-air-4.jpg', 8, 25990000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 2 MONTH), NOW()),
(18, 1, 'IP17P-256-TS',   'iPhone 17 Pro 256GB Titan Bạc VN/A',                  'Khung Titan Bạc kết hợp cụm camera ngang mới, chip Apple A19 Pro tản nhiệt buồng hơi và 3 camera 48MP.\n- Màn hình: 6.3 inch Super Retina XDR 120Hz chống chói\n- Chip xử lý: Apple A19 Pro 3nm, RAM 12GB, bộ nhớ 256GB\n- Camera: Bộ 3 camera 48MP toàn dải tiêu cự\n- Bảo hành: Chính hãng VN/A 12 tháng', '/assets/img/products/iphone-17-pro-max-4.jpg', '/assets/img/products/iphone-17-pro-max-1.jpg\n/assets/img/products/iphone-17-pro-max-2.jpg\n/assets/img/products/iphone-17-pro-max-3.jpg\n/assets/img/products/iphone-17-pro-max-5.jpg', 8, 31490000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 2 MONTH), NOW()),
(19, 1, 'IP17PM-256-TS',  'iPhone 17 Pro Max 256GB Titan Bạc VN/A',              'Flagship màn lớn 6.9 inch, bộ 3 camera 48MP zoom quang 5x–8x, chip A19 Pro 12GB RAM và pin 36 giờ.\n- Màn hình: 6.9 inch Super Retina XDR 120Hz, 2600 nit\n- Chip xử lý: Apple A19 Pro 3nm + tản nhiệt buồng hơi\n- Bộ nhớ: 256GB, RAM 12GB\n- Bảo hành: Chính hãng VN/A 12 tháng', '/assets/img/products/iphone-17-pro-max-1.jpg', '/assets/img/products/iphone-17-pro-max-2.jpg\n/assets/img/products/iphone-17-pro-max-3.jpg\n/assets/img/products/iphone-17-pro-max-4.jpg\n/assets/img/products/iphone-17-pro-max-5.jpg', 6, 35990000.00, 12, 1, 33990000.00, 6, 1, 1, DATE_SUB(NOW(), INTERVAL 2 MONTH), NOW()),
(20, 1, 'IP18PM-512-CB',  'iPhone 18 Pro Max 512GB Titan Đen Vũ Trụ VN/A',       'Siêu phẩm đầu bảng thế hệ mới: chip Apple A20 Pro 2nm đột phá, camera khẩu độ biến thiên cơ học và Tandem OLED.\n- Màn hình: 6.9 inch Tandem OLED LTPO 120Hz, 3000 nit\n- Chip xử lý: Apple A20 Pro 2nm, RAM 12GB, bộ nhớ 512GB\n- Pin Silicon-Carbon tới 39 giờ xem video, 5G Advance\n- Bảo hành: VIP điện tử 12 tháng 1 đổi 1', '/assets/img/products/iphone-18-pro-max-1.jpg', '/assets/img/products/iphone-18-pro-max-2.jpg\n/assets/img/products/iphone-18-pro-max-3.jpg\n/assets/img/products/iphone-18-pro-max-4.jpg\n/assets/img/products/iphone-18-pro-max-5.jpg', 5, 42990000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 1 MONTH), NOW()),
(21, 2, 'IPAD-PRO-M4-13', 'iPad Pro M4 13 inch Wi-Fi 512GB Bạc Silver',          'Trạm làm việc di động màn 13 inch Tandem OLED siêu mỏng 5.1mm, chip Apple M4 và SSD 512GB.\n- Màn hình: 13 inch Ultra Retina XDR Tandem OLED 120Hz\n- Chip xử lý: Apple M4, RAM 8GB, bộ nhớ 512GB\n- Hỗ trợ Apple Pencil Pro & Magic Keyboard nhôm\n- Bảo hành: Chính hãng Apple 12 tháng', '/assets/img/products/ipad-pro-m4-13-1.jpg', '/assets/img/products/ipad-pro-m4-13-2.jpg\n/assets/img/products/ipad-pro-m4-13-3.jpg\n/assets/img/products/ipad-pro-m4-13-4.jpg', 5, 39990000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 2 MONTH), NOW()),
(22, 2, 'IPAD-AIR-M2-13', 'iPad Air M2 13 inch Wi-Fi 256GB Ánh Sao',             'Không gian hiển thị 13 inch rộng hơn 30% cho ghi chú PDF, chia đôi màn hình và giải trí loa trầm kép.\n- Màn hình: 13 inch Liquid Retina 600 nit P3\n- Chip xử lý: Apple M2, RAM 8GB, bộ nhớ 256GB\n- Bảo hành: Chính hãng Apple 12 tháng', '/assets/img/products/ipad-air-m2-2.jpg', '/assets/img/products/ipad-air-m2-1.jpg\n/assets/img/products/ipad-air-m2-3.jpg\n/assets/img/products/ipad-air-m2-4.jpg', 6, 22990000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 2 MONTH), NOW()),
(23, 3, 'MBA-M3-15',      'MacBook Air M3 15 inch 16GB/512GB Ánh Sao',           'Màn hình lớn 15.3 inch siêu rộng trong thân máy mỏng 1.15cm màu Ánh Sao, 6 loa Spatial Audio và pin 18 giờ.\n- Màn hình: 15.3 inch Liquid Retina (2880 × 1864)\n- Chip xử lý: Apple M3 (8-core CPU, 10-core GPU)\n- RAM & SSD: 16GB / 512GB SSD\n- Bảo hành: Chính hãng Apple SA/A 12 tháng', '/assets/img/products/macbook-air-m3-15-1.jpg', '/assets/img/products/macbook-air-m3-15-2.jpg\n/assets/img/products/macbook-air-m3-15-3.jpg\n/assets/img/products/macbook-air-m3-15-4.jpg', 4, 34990000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 2 MONTH), NOW()),
(24, 3, 'MBP-M4-14',      'MacBook Pro M4 14 inch 16GB/512GB Đen Không Gian',    'Hiệu năng chuyên nghiệp chip Apple M4, màn hình Mini-LED Liquid Retina XDR 120Hz và pin kỷ lục 24 giờ.\n- Màn hình: 14.2 inch Liquid Retina XDR Mini-LED 120Hz\n- Chip xử lý: Apple M4 (10-core CPU, 10-core GPU)\n- Cổng: 3× Thunderbolt 4, HDMI 8K, khe thẻ SDXC, MagSafe 3\n- Bảo hành: Chính hãng Apple SA/A 12 tháng', '/assets/img/products/macbook-pro-m4-1.jpg', '/assets/img/products/macbook-pro-m4-2.jpg\n/assets/img/products/macbook-pro-m4-3.jpg\n/assets/img/products/macbook-pro-m4-4.jpg', 4, 42990000.00, 12, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 1 MONTH), NOW()),
(25, 4, 'COMBO-CHG-CASE', 'Combo Sạc nhanh Apple 20W + Ốp MagSafe Chính Hãng',   'Bộ đôi phụ kiện Apple thiết yếu tiết kiệm ngay 130,000 ₫ so với mua lẻ, áp cộng dồn Voucher tại giỏ hàng.\n- Bao gồm: Củ sạc nhanh Apple 20W USB-C PD + Ốp Silicone MagSafe chính hãng\n- Bảo hành: Điện tử chính hãng 6 tháng', '/assets/img/products/combo-charger-case-1.jpg', '/assets/img/products/combo-charger-case-2.jpg\n/assets/img/products/combo-charger-case-3.jpg\n/assets/img/products/combo-charger-case-4.jpg', 10, 1650000.00, 6, 0, NULL, 0, 0, 1, DATE_SUB(NOW(), INTERVAL 1 MONTH), NOW());

-- ----------------------------------------------------------------------------
-- 6. TỒN KHO HIỆN TẠI (PRODUCT_IN_STOCK) — Đủ 25 SKU
--    SKU 1..10 khớp chính xác 100% công thức: Tồn = Tổng Nhập - Tổng Xuất + Kiểm kê
-- ----------------------------------------------------------------------------
INSERT INTO product_in_stock (id, product_id, qty, price, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
(1,  1,  18, 29500000.00, 1, DATE_SUB(NOW(), INTERVAL 2 MONTH), DATE_SUB(NOW(), INTERVAL 6 HOUR)),
(2,  2,   4, 24200000.00, 1, DATE_SUB(NOW(), INTERVAL 1 MONTH), DATE_SUB(NOW(), INTERVAL 3 HOUR)),
(3,  3,  22, 19200000.00, 1, DATE_SUB(NOW(), INTERVAL 2 MONTH), DATE_SUB(NOW(), INTERVAL 2 DAY)),
(4,  4,   0, 25200000.00, 1, DATE_SUB(NOW(), INTERVAL 5 MONTH), DATE_SUB(NOW(), INTERVAL 1 MONTH)),
(5,  5,  14, 16900000.00, 1, DATE_SUB(NOW(), INTERVAL 5 MONTH), DATE_SUB(NOW(), INTERVAL 5 MONTH)),
(6,  6,   3, 25600000.00, 1, DATE_SUB(NOW(), INTERVAL 3 MONTH), DATE_SUB(NOW(), INTERVAL 3 MONTH)),
(7,  7,  12, 14800000.00, 1, DATE_SUB(NOW(), INTERVAL 4 MONTH), DATE_SUB(NOW(), INTERVAL 2 DAY)),
(8,  8,   9, 25200000.00, 1, DATE_SUB(NOW(), INTERVAL 3 MONTH), DATE_SUB(NOW(), INTERVAL 3 MONTH)),
(9,  9,   5,   360000.00, 1, DATE_SUB(NOW(), INTERVAL 4 MONTH), DATE_SUB(NOW(), INTERVAL 1 DAY)),
(10, 10,  0,   980000.00, 1, DATE_SUB(NOW(), INTERVAL 2 MONTH), DATE_SUB(NOW(), INTERVAL 5 DAY)),
(11, 11, 14,  3500000.00, 1, DATE_SUB(NOW(), INTERVAL 3 MONTH), NOW()),
(12, 12, 16,  7300000.00, 1, DATE_SUB(NOW(), INTERVAL 3 MONTH), NOW()),
(13, 13, 15,  9500000.00, 1, DATE_SUB(NOW(), INTERVAL 3 MONTH), NOW()),
(14, 14, 19, 11800000.00, 1, DATE_SUB(NOW(), INTERVAL 2 MONTH), NOW()),
(15, 15, 13, 14100000.00, 1, DATE_SUB(NOW(), INTERVAL 2 MONTH), NOW()),
(16, 16,  7, 34200000.00, 1, DATE_SUB(NOW(), INTERVAL 2 MONTH), NOW()),
(17, 17, 11, 23200000.00, 1, DATE_SUB(NOW(), INTERVAL 2 MONTH), NOW()),
(18, 18, 10, 28200000.00, 1, DATE_SUB(NOW(), INTERVAL 1 MONTH), NOW()),
(19, 19,  8, 32400000.00, 1, DATE_SUB(NOW(), INTERVAL 1 MONTH), NOW()),
(20, 20,  6, 38600000.00, 1, DATE_SUB(NOW(), INTERVAL 1 MONTH), NOW()),
(21, 21,  5, 35800000.00, 1, DATE_SUB(NOW(), INTERVAL 1 MONTH), NOW()),
(22, 22,  8, 20400000.00, 1, DATE_SUB(NOW(), INTERVAL 1 MONTH), NOW()),
(23, 23,  6, 31400000.00, 1, DATE_SUB(NOW(), INTERVAL 1 MONTH), NOW()),
(24, 24,  5, 38800000.00, 1, DATE_SUB(NOW(), INTERVAL 1 MONTH), NOW()),
(25, 25, 20,  1280000.00, 1, DATE_SUB(NOW(), INTERVAL 1 MONTH), NOW());

-- ----------------------------------------------------------------------------
-- 7. PHIẾU NHẬP KHO (type = 1) & PHIẾU XUẤT KHO (type = 2) LIÊN TỤC 6 THÁNG
--    120 chứng từ (60 Nhập + 60 Xuất) phủ đều 6 tháng cho cả 10 SKU:
--    - Nhóm Tăng mạnh: IP16PM, IP16P, Củ sạc 20W, Ốp MagSafe (R^2 ~ 0.98)
--    - Nhóm Ổn định:   IP16 Xanh, iPad Air M2, MacBook Air M3
--    - Nhóm Giảm dần:  IP15PM, IP15 Hồng, iPad Pro M4
--    Khớp toán học 100%: Tổng Nhập - Tổng Xuất + Kiểm kê = Tồn kho hiện tại
-- ----------------------------------------------------------------------------
INSERT INTO invoice (id, code, type, qty, price, product_id, supplier_id, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
-- Tháng -5 (dữ liệu chuẩn chuỗi thời gian ML)
(1, 'PN-2026-001', 1, 12, 31500000.00, 1, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(2, 'PX-2026-001', 2, 5, 34200000.00, 1, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(3, 'PN-2026-002', 1, 8, 26200000.00, 2, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(4, 'PX-2026-002', 2, 4, 28600000.00, 2, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(5, 'PN-2026-003', 1, 12, 20500000.00, 3, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(6, 'PX-2026-003', 2, 8, 22600000.00, 3, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(7, 'PN-2026-004', 1, 14, 27400000.00, 4, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(8, 'PX-2026-004', 2, 12, 29400000.00, 4, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(9, 'PN-2026-005', 1, 14, 17900000.00, 5, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(10, 'PX-2026-005', 2, 11, 19800000.00, 5, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(11, 'PN-2026-006', 1, 8, 26800000.00, 6, 2, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(12, 'PX-2026-006', 2, 7, 29100000.00, 6, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(13, 'PN-2026-007', 1, 8, 15200000.00, 7, 2, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(14, 'PX-2026-007', 2, 5, 16800000.00, 7, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(15, 'PN-2026-008', 1, 6, 25900000.00, 8, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(16, 'PX-2026-008', 2, 4, 28200000.00, 8, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(17, 'PN-2026-009', 1, 20, 390000.00, 9, 4, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(18, 'PX-2026-009', 2, 14, 520000.00, 9, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(19, 'PN-2026-010', 1, 12, 1050000.00, 10, 4, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(20, 'PX-2026-010', 2, 8, 1390000.00, 10, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s')),
-- Tháng -4 (dữ liệu chuẩn chuỗi thời gian ML)
(21, 'PN-2026-011', 1, 10, 31500000.00, 1, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(22, 'PX-2026-011', 2, 7, 34200000.00, 1, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(23, 'PN-2026-012', 1, 8, 26200000.00, 2, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(24, 'PX-2026-012', 2, 5, 28600000.00, 2, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(25, 'PN-2026-013', 1, 12, 20500000.00, 3, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(26, 'PX-2026-013', 2, 9, 22600000.00, 3, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(27, 'PN-2026-014', 1, 10, 27400000.00, 4, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(28, 'PX-2026-014', 2, 10, 29400000.00, 4, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(29, 'PN-2026-015', 1, 12, 17900000.00, 5, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(30, 'PX-2026-015', 2, 10, 19800000.00, 5, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(31, 'PN-2026-016', 1, 7, 26800000.00, 6, 2, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(32, 'PX-2026-016', 2, 6, 29100000.00, 6, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(33, 'PN-2026-017', 1, 8, 15200000.00, 7, 2, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(34, 'PX-2026-017', 2, 6, 16800000.00, 7, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(35, 'PN-2026-018', 1, 6, 25900000.00, 8, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(36, 'PX-2026-018', 2, 4, 28200000.00, 8, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(37, 'PN-2026-019', 1, 22, 390000.00, 9, 4, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(38, 'PX-2026-019', 2, 17, 520000.00, 9, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(39, 'PN-2026-020', 1, 12, 1050000.00, 10, 4, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(40, 'PX-2026-020', 2, 10, 1390000.00, 10, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s')),
-- Tháng -3 (dữ liệu chuẩn chuỗi thời gian ML)
(41, 'PN-2026-021', 1, 12, 31500000.00, 1, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(42, 'PX-2026-021', 2, 9, 34200000.00, 1, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(43, 'PN-2026-022', 1, 8, 26200000.00, 2, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(44, 'PX-2026-022', 2, 7, 28600000.00, 2, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(45, 'PN-2026-023', 1, 12, 20500000.00, 3, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(46, 'PX-2026-023', 2, 8, 22600000.00, 3, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(47, 'PN-2026-024', 1, 8, 27400000.00, 4, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(48, 'PX-2026-024', 2, 9, 29400000.00, 4, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(49, 'PN-2026-025', 1, 10, 17900000.00, 5, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(50, 'PX-2026-025', 2, 8, 19800000.00, 5, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(51, 'PN-2026-026', 1, 6, 26800000.00, 6, 2, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(52, 'PX-2026-026', 2, 6, 29100000.00, 6, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(53, 'PN-2026-027', 1, 7, 15200000.00, 7, 2, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(54, 'PX-2026-027', 2, 5, 16800000.00, 7, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(55, 'PN-2026-028', 1, 6, 25900000.00, 8, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(56, 'PX-2026-028', 2, 5, 28200000.00, 8, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(57, 'PN-2026-029', 1, 24, 390000.00, 9, 4, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(58, 'PX-2026-029', 2, 20, 520000.00, 9, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(59, 'PN-2026-030', 1, 14, 1050000.00, 10, 4, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(60, 'PX-2026-030', 2, 12, 1390000.00, 10, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s')),
-- Tháng -2 (dữ liệu chuẩn chuỗi thời gian ML)
(61, 'PN-2026-031', 1, 14, 31500000.00, 1, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(62, 'PX-2026-031', 2, 11, 34200000.00, 1, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(63, 'PN-2026-032', 1, 9, 26200000.00, 2, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(64, 'PX-2026-032', 2, 8, 28600000.00, 2, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(65, 'PN-2026-033', 1, 12, 20500000.00, 3, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(66, 'PX-2026-033', 2, 9, 22600000.00, 3, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(67, 'PN-2026-034', 1, 8, 27400000.00, 4, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(68, 'PX-2026-034', 2, 7, 29400000.00, 4, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(69, 'PN-2026-035', 1, 10, 17900000.00, 5, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(70, 'PX-2026-035', 2, 7, 19800000.00, 5, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(71, 'PN-2026-036', 1, 6, 26800000.00, 6, 2, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(72, 'PX-2026-036', 2, 5, 29100000.00, 6, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(73, 'PN-2026-037', 1, 7, 15200000.00, 7, 2, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(74, 'PX-2026-037', 2, 6, 16800000.00, 7, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(75, 'PN-2026-038', 1, 6, 25900000.00, 8, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(76, 'PX-2026-038', 2, 4, 28200000.00, 8, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(77, 'PN-2026-039', 1, 24, 390000.00, 9, 4, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(78, 'PX-2026-039', 2, 23, 520000.00, 9, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(79, 'PN-2026-040', 1, 15, 1050000.00, 10, 4, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(80, 'PX-2026-040', 2, 15, 1390000.00, 10, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s')),
-- Tháng -1 (dữ liệu chuẩn chuỗi thời gian ML)
(81, 'PN-2026-041', 1, 14, 31500000.00, 1, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(82, 'PX-2026-041', 2, 13, 34200000.00, 1, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(83, 'PN-2026-042', 1, 10, 26200000.00, 2, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(84, 'PX-2026-042', 2, 10, 28600000.00, 2, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(85, 'PN-2026-043', 1, 13, 20500000.00, 3, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(86, 'PX-2026-043', 2, 9, 22600000.00, 3, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(87, 'PN-2026-044', 1, 6, 27400000.00, 4, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(88, 'PX-2026-044', 2, 6, 29400000.00, 4, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(89, 'PN-2026-045', 1, 8, 17900000.00, 5, 3, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(90, 'PX-2026-045', 2, 6, 19800000.00, 5, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(91, 'PN-2026-046', 1, 4, 26800000.00, 6, 2, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(92, 'PX-2026-046', 2, 4, 29100000.00, 6, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(93, 'PN-2026-047', 1, 7, 15200000.00, 7, 2, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(94, 'PX-2026-047', 2, 5, 16800000.00, 7, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(95, 'PN-2026-048', 1, 6, 25900000.00, 8, 1, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(96, 'PX-2026-048', 2, 5, 28200000.00, 8, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(97, 'PN-2026-049', 1, 26, 390000.00, 9, 4, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(98, 'PX-2026-049', 2, 27, 520000.00, 9, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(99, 'PN-2026-050', 1, 16, 1050000.00, 10, 4, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(100, 'PX-2026-050', 2, 18, 1390000.00, 10, NULL, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s')),
-- Tháng -0 (dữ liệu chuẩn chuỗi thời gian ML)
(101, 'PN-2026-051', 1, 16, 31500000.00, 1, 1, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 25 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 25 HOUR))),
(102, 'PX-2026-051', 2, 15, 34200000.00, 1, NULL, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 13 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 13 HOUR))),
(103, 'PN-2026-052', 1, 8, 26200000.00, 2, 3, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 24 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 24 HOUR))),
(104, 'PX-2026-052', 2, 12, 28600000.00, 2, NULL, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 12 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 12 HOUR))),
(105, 'PN-2026-053', 1, 12, 20500000.00, 3, 3, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 23 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 23 HOUR))),
(106, 'PX-2026-053', 2, 8, 22600000.00, 3, NULL, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 11 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 11 HOUR))),
(107, 'PN-2026-054', 1, 2, 27400000.00, 4, 1, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 22 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 22 HOUR))),
(108, 'PX-2026-054', 2, 4, 29400000.00, 4, NULL, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 10 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 10 HOUR))),
(109, 'PN-2026-055', 1, 6, 17900000.00, 5, 3, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 21 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 21 HOUR))),
(110, 'PX-2026-055', 2, 4, 19800000.00, 5, NULL, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 9 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 9 HOUR))),
(111, 'PN-2026-056', 1, 3, 26800000.00, 6, 2, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 20 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 20 HOUR))),
(112, 'PX-2026-056', 2, 3, 29100000.00, 6, NULL, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 8 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 8 HOUR))),
(113, 'PN-2026-057', 1, 7, 15200000.00, 7, 2, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 19 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 19 HOUR))),
(114, 'PX-2026-057', 2, 6, 16800000.00, 7, NULL, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 7 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 7 HOUR))),
(115, 'PN-2026-058', 1, 5, 25900000.00, 8, 1, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 18 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 18 HOUR))),
(116, 'PX-2026-058', 2, 4, 28200000.00, 8, NULL, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 6 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 6 HOUR))),
(117, 'PN-2026-059', 1, 22, 390000.00, 9, 4, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 17 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 17 HOUR))),
(118, 'PX-2026-059', 2, 30, 520000.00, 9, NULL, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 5 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 5 HOUR))),
(119, 'PN-2026-060', 1, 14, 1050000.00, 10, 4, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 16 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 16 HOUR))),
(120, 'PX-2026-060', 2, 20, 1390000.00, 10, NULL, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 4 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 4 HOUR)));

-- ----------------------------------------------------------------------------
-- 8. PHIẾU KIỂM KÊ KHO (STOCK_CHECK) — Có cả lệch dương (+) và lệch âm (-)
-- ----------------------------------------------------------------------------
INSERT INTO stock_check (id, code, product_id, system_qty, actual_qty, difference_qty, reason, checked_by, check_date, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
(1, 'KK-2026-001', 7, 11, 12,  1, 'Tìm thấy 1 máy tại kệ trưng bày VIP chưa cộng tồn kho chính', 'Trần Thu Hà',      GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:30:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 3 HOUR)), 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:30:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 3 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:30:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 3 HOUR))),
(2, 'KK-2026-002', 9,  7,  5, -2, 'Loại 2 củ sạc lỗi cổng USB-C chuyển kho bảo hành NCC',       'Lê Hoàng Nam',     GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:45:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 2 HOUR)), 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:45:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 2 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:45:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 2 HOUR))),
(3, 'KK-2026-003', 2,  5,  4, -1, 'Chuyển 1 máy mẫu sang quầy trải nghiệm khách hàng tầng 1',   'Nguyễn Minh Quân', GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 10:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 1 HOUR)), 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 10:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 1 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 10:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 1 HOUR)));

-- ----------------------------------------------------------------------------
-- 9. NHẬT KÝ BIẾN ĐỘNG KHO (HISTORY) — Đồng bộ 123 dòng với Phiếu & Kiểm kê
-- ----------------------------------------------------------------------------
INSERT INTO history (id, action_name, type, qty, product_id, price, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
-- Tháng -5
(1, 'Add', 1, 12, 1, 31500000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(2, 'Add', 2, 5, 1, 34200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(3, 'Add', 1, 8, 2, 26200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(4, 'Add', 2, 4, 2, 28600000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(5, 'Add', 1, 12, 3, 20500000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(6, 'Add', 2, 8, 3, 22600000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(7, 'Add', 1, 14, 4, 27400000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(8, 'Add', 2, 12, 4, 29400000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(9, 'Add', 1, 14, 5, 17900000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(10, 'Add', 2, 11, 5, 19800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(11, 'Add', 1, 8, 6, 26800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(12, 'Add', 2, 7, 6, 29100000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(13, 'Add', 1, 8, 7, 15200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(14, 'Add', 2, 5, 7, 16800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(15, 'Add', 1, 6, 8, 25900000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(16, 'Add', 2, 4, 8, 28200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(17, 'Add', 1, 20, 9, 390000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(18, 'Add', 2, 14, 9, 520000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(19, 'Add', 1, 12, 10, 1050000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(20, 'Add', 2, 8, 10, 1390000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s')),
-- Tháng -4
(21, 'Add', 1, 10, 1, 31500000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(22, 'Add', 2, 7, 1, 34200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(23, 'Add', 1, 8, 2, 26200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(24, 'Add', 2, 5, 2, 28600000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(25, 'Add', 1, 12, 3, 20500000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(26, 'Add', 2, 9, 3, 22600000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(27, 'Add', 1, 10, 4, 27400000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(28, 'Add', 2, 10, 4, 29400000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(29, 'Add', 1, 12, 5, 17900000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(30, 'Add', 2, 10, 5, 19800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(31, 'Add', 1, 7, 6, 26800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(32, 'Add', 2, 6, 6, 29100000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(33, 'Add', 1, 8, 7, 15200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(34, 'Add', 2, 6, 7, 16800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(35, 'Add', 1, 6, 8, 25900000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(36, 'Add', 2, 4, 8, 28200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(37, 'Add', 1, 22, 9, 390000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(38, 'Add', 2, 17, 9, 520000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(39, 'Add', 1, 12, 10, 1050000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(40, 'Add', 2, 10, 10, 1390000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 4 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s')),
-- Tháng -3
(41, 'Add', 1, 12, 1, 31500000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(42, 'Add', 2, 9, 1, 34200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(43, 'Add', 1, 8, 2, 26200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(44, 'Add', 2, 7, 2, 28600000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(45, 'Add', 1, 12, 3, 20500000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(46, 'Add', 2, 8, 3, 22600000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(47, 'Add', 1, 8, 4, 27400000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(48, 'Add', 2, 9, 4, 29400000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(49, 'Add', 1, 10, 5, 17900000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(50, 'Add', 2, 8, 5, 19800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(51, 'Add', 1, 6, 6, 26800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(52, 'Add', 2, 6, 6, 29100000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(53, 'Add', 1, 7, 7, 15200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(54, 'Add', 2, 5, 7, 16800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(55, 'Add', 1, 6, 8, 25900000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(56, 'Add', 2, 5, 8, 28200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(57, 'Add', 1, 24, 9, 390000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(58, 'Add', 2, 20, 9, 520000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(59, 'Add', 1, 14, 10, 1050000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(60, 'Add', 2, 12, 10, 1390000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 3 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s')),
-- Tháng -2
(61, 'Add', 1, 14, 1, 31500000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(62, 'Add', 2, 11, 1, 34200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(63, 'Add', 1, 9, 2, 26200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(64, 'Add', 2, 8, 2, 28600000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(65, 'Add', 1, 12, 3, 20500000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(66, 'Add', 2, 9, 3, 22600000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(67, 'Add', 1, 8, 4, 27400000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(68, 'Add', 2, 7, 4, 29400000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(69, 'Add', 1, 10, 5, 17900000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(70, 'Add', 2, 7, 5, 19800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(71, 'Add', 1, 6, 6, 26800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(72, 'Add', 2, 5, 6, 29100000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(73, 'Add', 1, 7, 7, 15200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(74, 'Add', 2, 6, 7, 16800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(75, 'Add', 1, 6, 8, 25900000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(76, 'Add', 2, 4, 8, 28200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(77, 'Add', 1, 24, 9, 390000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(78, 'Add', 2, 23, 9, 520000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(79, 'Add', 1, 15, 10, 1050000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(80, 'Add', 2, 15, 10, 1390000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s')),
-- Tháng -1
(81, 'Add', 1, 14, 1, 31500000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(82, 'Add', 2, 13, 1, 34200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-15 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(83, 'Add', 1, 10, 2, 26200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(84, 'Add', 2, 10, 2, 28600000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-16 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(85, 'Add', 1, 13, 3, 20500000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(86, 'Add', 2, 9, 3, 22600000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-17 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(87, 'Add', 1, 6, 4, 27400000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-07 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(88, 'Add', 2, 6, 4, 29400000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-18 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(89, 'Add', 1, 8, 5, 17900000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-08 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(90, 'Add', 2, 6, 5, 19800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-19 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(91, 'Add', 1, 4, 6, 26800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-09 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(92, 'Add', 2, 4, 6, 29100000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-20 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(93, 'Add', 1, 7, 7, 15200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-03 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(94, 'Add', 2, 5, 7, 16800000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-21 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(95, 'Add', 1, 6, 8, 25900000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-04 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(96, 'Add', 2, 5, 8, 28200000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-22 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(97, 'Add', 1, 26, 9, 390000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-05 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(98, 'Add', 2, 27, 9, 520000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-23 15:15:00'), '%Y-%m-%d %H:%i:%s')),
(99, 'Add', 1, 16, 10, 1050000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-06 09:30:00'), '%Y-%m-%d %H:%i:%s')),
(100, 'Add', 2, 18, 10, 1390000.00, 1, STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s'), STR_TO_DATE(DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 1 MONTH), '%Y-%m-14 15:15:00'), '%Y-%m-%d %H:%i:%s')),
-- Tháng -0
(101, 'Add', 1, 16, 1, 31500000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 25 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 25 HOUR))),
(102, 'Add', 2, 15, 1, 34200000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 13 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 13 HOUR))),
(103, 'Add', 1, 8, 2, 26200000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 24 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 24 HOUR))),
(104, 'Add', 2, 12, 2, 28600000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 12 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 12 HOUR))),
(105, 'Add', 1, 12, 3, 20500000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 23 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 23 HOUR))),
(106, 'Add', 2, 8, 3, 22600000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 11 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 11 HOUR))),
(107, 'Add', 1, 2, 4, 27400000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 22 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 22 HOUR))),
(108, 'Add', 2, 4, 4, 29400000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 10 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 10 HOUR))),
(109, 'Add', 1, 6, 5, 17900000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 21 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 21 HOUR))),
(110, 'Add', 2, 4, 5, 19800000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 9 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 9 HOUR))),
(111, 'Add', 1, 3, 6, 26800000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 20 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 20 HOUR))),
(112, 'Add', 2, 3, 6, 29100000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 8 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 8 HOUR))),
(113, 'Add', 1, 7, 7, 15200000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 19 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 19 HOUR))),
(114, 'Add', 2, 6, 7, 16800000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 7 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 7 HOUR))),
(115, 'Add', 1, 5, 8, 25900000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 18 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 18 HOUR))),
(116, 'Add', 2, 4, 8, 28200000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 6 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 6 HOUR))),
(117, 'Add', 1, 22, 9, 390000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 17 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 17 HOUR))),
(118, 'Add', 2, 30, 9, 520000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 5 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 5 HOUR))),
(119, 'Add', 1, 14, 10, 1050000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 16 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 08:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 16 HOUR))),
(120, 'Add', 2, 20, 10, 1390000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 4 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 4 HOUR))),
-- Nhật ký kiểm kê gần nhất
(121, 'Kiểm kê (+1)', 1, 1, 7, 15200000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:30:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 3 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:30:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 3 HOUR))),
(122, 'Kiểm kê (-2)', 2, 2, 9, 390000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:45:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 2 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 09:45:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 2 HOUR))),
(123, 'Kiểm kê (-1)', 2, 1, 2, 26200000.00, 1, GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 10:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 1 HOUR)), GREATEST(STR_TO_DATE(DATE_FORMAT(NOW(), '%Y-%m-01 10:00:00'), '%Y-%m-%d %H:%i:%s'), DATE_SUB(NOW(), INTERVAL 1 HOUR)));

-- ----------------------------------------------------------------------------
-- 10. BẢNG THƯƠNG MẠI & DỊCH VỤ HẬU MÃI (VOUCHER, ORDER, REVIEW, WARRANTY)
-- ----------------------------------------------------------------------------
CREATE TABLE voucher (
  id INT NOT NULL AUTO_INCREMENT,
  code VARCHAR(40) NOT NULL,
  name VARCHAR(150) NOT NULL,
  discount_type VARCHAR(20) NOT NULL,
  discount_value DECIMAL(15,2) NOT NULL,
  max_discount DECIMAL(15,2) NULL,
  min_order_amount DECIMAL(15,2) NOT NULL DEFAULT 0.00,
  usage_limit INT NOT NULL DEFAULT 100,
  used_count INT NOT NULL DEFAULT 0,
  start_date DATE NULL,
  end_date DATE NULL,
  banner_theme VARCHAR(30) NULL DEFAULT 'APPLE_BLUE',
  banner_url VARCHAR(255) NULL,
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_voucher_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE sales_order (
  id INT NOT NULL AUTO_INCREMENT,
  order_code VARCHAR(50) NOT NULL,
  user_id INT NOT NULL,
  receiver_name VARCHAR(120) NOT NULL,
  receiver_phone VARCHAR(30) NOT NULL,
  shipping_address VARCHAR(300) NOT NULL,
  note VARCHAR(500) NULL,
  subtotal DECIMAL(15,2) NOT NULL DEFAULT 0.00,
  discount_amount DECIMAL(15,2) NOT NULL DEFAULT 0.00,
  total_amount DECIMAL(15,2) NOT NULL DEFAULT 0.00,
  voucher_code VARCHAR(40) NULL,
  payment_method VARCHAR(20) NOT NULL DEFAULT 'COD',
  payment_status VARCHAR(25) NOT NULL DEFAULT 'UNPAID',
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  stock_deducted BIT(1) NOT NULL DEFAULT b'0',
  approved_by VARCHAR(80) NULL,
  approved_at DATETIME(6) NULL,
  cancel_reason VARCHAR(300) NULL,
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sales_order_code (order_code),
  KEY idx_so_user (user_id),
  CONSTRAINT fk_so_user FOREIGN KEY (user_id) REFERENCES `user` (ID)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE sales_order_item (
  id INT NOT NULL AUTO_INCREMENT,
  order_id INT NOT NULL,
  product_id INT NOT NULL,
  product_code VARCHAR(50) NOT NULL,
  product_name VARCHAR(150) NOT NULL,
  qty INT NOT NULL,
  unit_price DECIMAL(15,2) NOT NULL,
  line_total DECIMAL(15,2) NOT NULL,
  warranty_months INT NOT NULL DEFAULT 12,
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_soi_order (order_id),
  KEY idx_soi_product (product_id),
  CONSTRAINT fk_soi_order FOREIGN KEY (order_id) REFERENCES sales_order (id),
  CONSTRAINT fk_soi_product FOREIGN KEY (product_id) REFERENCES product_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE product_review (
  id INT NOT NULL AUTO_INCREMENT,
  product_id INT NOT NULL,
  user_id INT NOT NULL,
  rating INT NOT NULL DEFAULT 5,
  comment LONGTEXT NOT NULL,
  verified_purchase BIT(1) NOT NULL DEFAULT b'0',
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_rev_product (product_id),
  KEY idx_rev_user (user_id),
  CONSTRAINT fk_rev_product FOREIGN KEY (product_id) REFERENCES product_info (id),
  CONSTRAINT fk_rev_user FOREIGN KEY (user_id) REFERENCES `user` (ID)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE service_ticket (
  id INT NOT NULL AUTO_INCREMENT,
  ticket_code VARCHAR(50) NOT NULL,
  user_id INT NULL,
  product_id INT NULL,
  order_code VARCHAR(50) NULL,
  service_type VARCHAR(25) NOT NULL DEFAULT 'WARRANTY',
  customer_name VARCHAR(120) NOT NULL,
  customer_phone VARCHAR(30) NOT NULL,
  serial_number VARCHAR(80) NULL,
  issue_description LONGTEXT NOT NULL,
  admin_response LONGTEXT NULL,
  handled_by VARCHAR(80) NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
  active_flag INT NOT NULL DEFAULT 1,
  CREATE_DATE DATETIME(6) NOT NULL,
  UPDATE_DATE DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_service_ticket_code (ticket_code),
  KEY idx_st_user (user_id),
  KEY idx_st_product (product_id),
  CONSTRAINT fk_st_user FOREIGN KEY (user_id) REFERENCES `user` (ID),
  CONSTRAINT fk_st_product FOREIGN KEY (product_id) REFERENCES product_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO voucher (id, code, name, discount_type, discount_value, max_discount, min_order_amount, usage_limit, used_count, start_date, end_date, banner_theme, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
(1, 'APPLE10',     'Giảm 10% tối đa 2.000.000₫ cho đơn từ 5 triệu',           'PERCENT', 10.00,     2000000.00,  5000000.00, 200, 0, DATE_SUB(CURDATE(), INTERVAL 7 DAY), DATE_ADD(CURDATE(), INTERVAL 1 YEAR), 'APPLE_BLUE',    1, NOW(), NOW()),
(2, 'WELCOME500K', 'Ưu đãi khách mới: Giảm 500.000₫ cho đơn từ 10 triệu',     'FIXED',   500000.00, NULL,       10000000.00, 100, 1, DATE_SUB(CURDATE(), INTERVAL 7 DAY), DATE_ADD(CURDATE(), INTERVAL 1 YEAR), 'MIDNIGHT_GOLD', 1, NOW(), NOW()),
(3, 'FREESHIP100', 'Trợ giá 100.000₫ cho mọi đơn từ 1 triệu',                 'FIXED',   100000.00, NULL,        1000000.00, 300, 0, DATE_SUB(CURDATE(), INTERVAL 7 DAY), DATE_ADD(CURDATE(), INTERVAL 1 YEAR), 'EMERALD_TECH',  1, NOW(), NOW()),
(4, 'NOEL2026',    'Giáng Sinh An Lành: Giảm ngay 800.000₫ cho đơn từ 15 triệu','FIXED', 800000.00, NULL,       15000000.00,  80, 0, DATE_SUB(CURDATE(), INTERVAL 7 DAY), DATE_ADD(CURDATE(), INTERVAL 1 YEAR), 'CHRISTMAS_RED', 1, NOW(), NOW());

INSERT INTO sales_order (id, order_code, user_id, receiver_name, receiver_phone, shipping_address, note, subtotal, discount_amount, total_amount, voucher_code, payment_method, payment_status, status, stock_deducted, approved_by, approved_at, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
(1, 'DH-20261120-1001', 4, 'Phạm Minh Anh', '0909123456', 'Số 141 Chiến Thắng, Tân Triều, Thanh Trì, Hà Nội', 'Giao giờ hành chính, kiểm tra seal trước khi thanh toán.', 32990000.00, 500000.00, 32490000.00, 'WELCOME500K', 'VIETQR', 'PAID', 'COMPLETED', b'1', 'admin', DATE_SUB(NOW(), INTERVAL 12 DAY), 1, DATE_SUB(NOW(), INTERVAL 12 DAY), DATE_SUB(NOW(), INTERVAL 10 DAY));

INSERT INTO sales_order_item (id, order_id, product_id, product_code, product_name, qty, unit_price, line_total, warranty_months, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
(1, 1, 1, 'IP16PM-256-DT', 'iPhone 16 Pro Max 256GB Titan Sa Mạc', 1, 32990000.00, 32990000.00, 12, 1, DATE_SUB(NOW(), INTERVAL 12 DAY), DATE_SUB(NOW(), INTERVAL 12 DAY));

INSERT INTO product_review (id, product_id, user_id, rating, comment, verified_purchase, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
(1,  1, 4, 5, 'Máy nguyên seal VN/A, đóng gói cực kỳ cẩn thận, giao nhanh trong ngày và check bảo hành chính hãng đầy đủ.', b'1', 1, DATE_SUB(NOW(), INTERVAL 8 DAY), DATE_SUB(NOW(), INTERVAL 8 DAY)),
(2,  2, 4, 5, 'Màn hình đẹp, pin trâu, nhân viên tư vấn nhiệt tình và hỗ trợ chuyển dữ liệu iCloud miễn phí.', b'0', 1, DATE_SUB(NOW(), INTERVAL 7 DAY), DATE_SUB(NOW(), INTERVAL 7 DAY)),
(3,  3, 4, 4, 'Màu Xanh Lưu Ly ngoài đời cực kỳ nổi bật, giá bán hợp lý sau khi áp mã giảm giá.', b'0', 1, DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY)),
(4, 14, 4, 5, 'iPhone 13 Đêm Xanh Thẳm tầm giá hơn 13 triệu quá ngon, chạy mượt và pin dùng thoải mái cả ngày.', b'0', 1, DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY)),
(5, 19, 4, 5, 'iPhone 17 Pro Max Titan Bạc thiết kế cụm camera ngang cực sang, chụp zoom 5x sắc nét vượt trội.', b'0', 1, DATE_SUB(NOW(), INTERVAL 4 DAY), DATE_SUB(NOW(), INTERVAL 4 DAY)),
(6, 20, 4, 5, 'iPhone 18 Pro Max Titan Đen Vũ Trụ thực sự đẳng cấp, màn hình siêu sáng và tốc độ xử lý quá nhanh.', b'0', 1, DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY)),
(7, 24, 4, 5, 'MacBook Pro M4 14 inch Đen Không Gian màn hình XDR 120Hz đẹp xuất sắc, đầy đủ cổng HDMI và khe thẻ SD.', b'0', 1, DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY));

INSERT INTO service_ticket (id, ticket_code, user_id, product_id, order_code, service_type, customer_name, customer_phone, serial_number, issue_description, admin_response, handled_by, status, active_flag, CREATE_DATE, UPDATE_DATE) VALUES
(1, 'BH-20261201-101', 4, 1, 'DH-20261120-1001', 'CONSULT', 'Phạm Minh Anh', '0909123456', 'DN8X4K92APPLE', 'Cần hướng dẫn kích hoạt gói bảo hành điện tử và cài đặt sao lưu iCloud miễn phí tại cửa hàng.', 'Bộ phận kỹ thuật đã tiếp nhận và kích hoạt bảo hành điện tử 12 tháng cho máy. Quý khách có thể ghé quầy dịch vụ 8h30–20h00.', 'admin', 'RESOLVED', 1, DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY));

SET FOREIGN_KEY_CHECKS = 1;

-- Kiểm tra nhanh kết quả sau khi chạy:
SELECT 'roles' AS bang, COUNT(*) AS so_dong FROM role
UNION ALL SELECT 'users', COUNT(*) FROM `user`
UNION ALL SELECT 'menus', COUNT(*) FROM menu
UNION ALL SELECT 'auths', COUNT(*) FROM auth
UNION ALL SELECT 'categories', COUNT(*) FROM category
UNION ALL SELECT 'suppliers', COUNT(*) FROM supplier
UNION ALL SELECT 'products', COUNT(*) FROM product_info
UNION ALL SELECT 'stocks', COUNT(*) FROM product_in_stock
UNION ALL SELECT 'invoices', COUNT(*) FROM invoice
UNION ALL SELECT 'stock_checks', COUNT(*) FROM stock_check
UNION ALL SELECT 'histories', COUNT(*) FROM history
UNION ALL SELECT 'vouchers', COUNT(*) FROM voucher
UNION ALL SELECT 'sales_orders', COUNT(*) FROM sales_order
UNION ALL SELECT 'reviews', COUNT(*) FROM product_review
UNION ALL SELECT 'service_tickets', COUNT(*) FROM service_ticket;
