package inventory.Config;

import inventory.dao.*;
import inventory.dao.entity.*;
import inventory.utils.HashingPassword;
import inventory.utils.constant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Tự động khởi tạo dữ liệu thương mại & dịch vụ (idempotent) khi ứng dụng khởi chạy:
 * - Vai trò CUSTOMER và tài khoản khách hàng mẫu (customer / 123456)
 * - Giá bán niêm yết (sell_price) & thời hạn bảo hành (warranty_months) cho sản phẩm hiện có
 * - 3 mã Voucher khuyến mãi mẫu, đánh giá sản phẩm mẫu, đơn hàng & phiếu bảo hành mẫu
 * - Nhóm menu Quản trị "Bán hàng & Dịch vụ" (Đơn hàng, Voucher, Bảo hành) và phân quyền Auth
 */
@Component
@Order(20)
public class EcommerceDataSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(EcommerceDataSeeder.class);

    private final RoleDAO roleDAO;
    private final UserDAO userDAO;
    private final UserRoleDAO userRoleDAO;
    private final MenuDAO menuDAO;
    private final AuthDAO authDAO;
    private final CategoryDAO categoryDAO;
    private final productInfoDA0 productInfoDAO;
    private final ProductinStockDAO productInStockDAO;
    private final VoucherDAO voucherDAO;
    private final SalesOrderDAO salesOrderDAO;
    private final ProductReviewDAO reviewDAO;
    private final ServiceTicketDAO serviceTicketDAO;
    private final inventory.service.FlashSaleService flashSaleService;
    private final inventory.service.VoucherService voucherService;

    public EcommerceDataSeeder(RoleDAO roleDAO,
                               UserDAO userDAO,
                               UserRoleDAO userRoleDAO,
                               MenuDAO menuDAO,
                               AuthDAO authDAO,
                               CategoryDAO categoryDAO,
                               productInfoDA0 productInfoDAO,
                               ProductinStockDAO productInStockDAO,
                               VoucherDAO voucherDAO,
                               SalesOrderDAO salesOrderDAO,
                               ProductReviewDAO reviewDAO,
                               ServiceTicketDAO serviceTicketDAO,
                               inventory.service.FlashSaleService flashSaleService,
                               inventory.service.VoucherService voucherService) {
        this.roleDAO = roleDAO;
        this.userDAO = userDAO;
        this.userRoleDAO = userRoleDAO;
        this.menuDAO = menuDAO;
        this.authDAO = authDAO;
        this.categoryDAO = categoryDAO;
        this.productInfoDAO = productInfoDAO;
        this.productInStockDAO = productInStockDAO;
        this.voucherDAO = voucherDAO;
        this.salesOrderDAO = salesOrderDAO;
        this.reviewDAO = reviewDAO;
        this.serviceTicketDAO = serviceTicketDAO;
        this.flashSaleService = flashSaleService;
        this.voucherService = voucherService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        try {
            Role customerRole = ensureCustomerRole();
            User demoCustomer = ensureDemoCustomer(customerRole);
            ensureExtendedAppleCatalog();
            List<ProductInfo> products = ensureProductSellPrices();
            ensureSampleVouchers();
            ensureSampleOrderAndWarranty(demoCustomer, products);
            ensureSampleReviews(demoCustomer, products);
            ensureAdminEcommerceMenus();
            flashSaleService.seedDefaultFlashSalesIfEmpty();
            voucherService.regenerateAllBanners(true);
        } catch (Exception ex) {
            log.warn("EcommerceDataSeeder skipped due to: {}", ex.getMessage());
        }
    }

    private Role ensureCustomerRole() {
        List<Role> roles = roleDAO.findAll("", null, null);
        if (roles != null) {
            for (Role r : roles) {
                if (constant.ROLE_CUSTOMER.equalsIgnoreCase(r.getRoleName())) {
                    return r;
                }
            }
        }
        Instant now = Instant.now();
        Role role = new Role();
        role.setRoleName(constant.ROLE_CUSTOMER);
        role.setDescription("Khách hàng mua sắm trực tuyến & theo dõi bảo hành");
        role.setActiveFlag(1);
        role.setCreateDate(now);
        role.setUpdateDate(now);
        roleDAO.save(role);
        log.info("Auto-created role CUSTOMER");
        return role;
    }

    private User ensureDemoCustomer(Role customerRole) {
        List<User> existing = userDAO.findByProperty("userName", "customer");
        if (existing != null && !existing.isEmpty()) {
            return existing.get(0);
        }
        Instant now = Instant.now();
        User u = new User();
        u.setUserName("customer");
        u.setPassword(HashingPassword.hashPassword("123456"));
        u.setName("Phạm Minh Anh");
        u.setEmail("customer@inventorypro.vn");
        u.setActiveFlag(1);
        u.setCreateDate(now);
        u.setUpdateDate(now);
        userDAO.save(u);

        UserRole ur = new UserRole();
        ur.setUser(u);
        ur.setRole(customerRole);
        ur.setActiveFlag(1);
        ur.setCreateDate(now);
        ur.setUpdateDate(now);
        userRoleDAO.save(ur);
        log.info("Auto-created demo customer account: customer / 123456");
        return u;
    }

    private static class SeedSku {
        final String catCode;
        final String code;
        final String name;
        final String imgUrl;
        final String galleryUrls;
        final int minStock;
        final BigDecimal sellPrice;
        final BigDecimal costPrice;
        final int initialQty;
        final int warrantyMonths;

        SeedSku(String catCode, String code, String name, String imgUrl, String galleryUrls,
                int minStock, String sellPrice, String costPrice, int initialQty, int warrantyMonths) {
            this.catCode = catCode;
            this.code = code;
            this.name = name;
            this.imgUrl = imgUrl;
            this.galleryUrls = galleryUrls;
            this.minStock = minStock;
            this.sellPrice = new BigDecimal(sellPrice);
            this.costPrice = new BigDecimal(costPrice);
            this.initialQty = initialQty;
            this.warrantyMonths = warrantyMonths;
        }
    }

    private List<SeedSku> buildMaster25Catalog() {
        List<SeedSku> list = new ArrayList<>();
        // 1..10: 10 Core SKUs (giữ nguyên mã chuẩn khớp 100% chuỗi dữ liệu ML 6 tháng)
        list.add(new SeedSku("CAT-IPHONE", "IP16PM-256-DT", "iPhone 16 Pro Max 256GB Titan Sa Mạc",
                "/assets/img/products/iphone-16-pro-max-1.jpg",
                "/assets/img/products/iphone-16-pro-max-2.jpg\n/assets/img/products/iphone-16-pro-max-3.jpg\n/assets/img/products/iphone-16-pro-max-4.jpg\n/assets/img/products/iphone-16-pro-max-5.jpg",
                10, "32990000", "29500000", 18, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP16P-128-NT", "iPhone 16 Pro 128GB Titan Tự Nhiên",
                "/assets/img/products/iphone-16-pro-1.jpg",
                "/assets/img/products/iphone-16-pro-2.jpg\n/assets/img/products/iphone-16-pro-3.jpg\n/assets/img/products/iphone-16-pro-4.jpg",
                10, "26990000", "24200000", 6, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP16-128-UL", "iPhone 16 128GB Xanh Lưu Ly",
                "/assets/img/products/iphone-16-blue-1.jpg",
                "/assets/img/products/iphone-16-blue-2.jpg\n/assets/img/products/iphone-16-blue-3.jpg\n/assets/img/products/iphone-16-blue-4.jpg",
                10, "21490000", "19200000", 22, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP15PM-256-BT", "iPhone 15 Pro Max 256GB Titan Xanh",
                "/assets/img/products/iphone-15-pro-max-1.jpg",
                "/assets/img/products/iphone-15-pro-max-2.jpg\n/assets/img/products/iphone-15-pro-max-3.jpg\n/assets/img/products/iphone-15-pro-max-4.jpg",
                8, "27990000", "25200000", 9, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP15-128-PK", "iPhone 15 128GB Hồng Pastel",
                "/assets/img/products/iphone-15-pink-1.jpg",
                "/assets/img/products/iphone-15-pink-2.jpg\n/assets/img/products/iphone-15-pink-3.jpg\n/assets/img/products/iphone-15-pink-4.jpg\n/assets/img/products/iphone-15-pink-5.jpg",
                8, "18990000", "16900000", 14, 12));
        list.add(new SeedSku("CAT-IPAD", "IPAD-PRO-M4", "iPad Pro M4 11 inch Wi-Fi 256GB Đen Không Gian",
                "/assets/img/products/ipad-pro-m4-1.jpg",
                "/assets/img/products/ipad-pro-m4-2.jpg\n/assets/img/products/ipad-pro-m4-3.jpg\n/assets/img/products/ipad-pro-m4-4.jpg",
                6, "28490000", "25600000", 7, 12));
        list.add(new SeedSku("CAT-IPAD", "IPAD-AIR-M2", "iPad Air M2 11 inch Wi-Fi 128GB Ánh Sao",
                "/assets/img/products/ipad-air-m2-1.jpg",
                "/assets/img/products/ipad-air-m2-2.jpg\n/assets/img/products/ipad-air-m2-3.jpg\n/assets/img/products/ipad-air-m2-4.jpg",
                6, "16490000", "14800000", 12, 12));
        list.add(new SeedSku("CAT-MACBOOK", "MBA-M3-13", "MacBook Air M3 13 inch 16GB/256GB Đêm Xanh Thẳm",
                "/assets/img/products/macbook-air-m3-1.jpg",
                "/assets/img/products/macbook-air-m3-2.jpg\n/assets/img/products/macbook-air-m3-3.jpg\n/assets/img/products/macbook-air-m3-4.jpg",
                5, "27990000", "25200000", 9, 12));
        list.add(new SeedSku("CAT-ACC", "CHG-20W-USBC", "Củ sạc nhanh Apple USB-C 20W Chính Hãng",
                "/assets/img/products/apple-charger-20w-1.jpg",
                "/assets/img/products/apple-charger-20w-2.jpg\n/assets/img/products/apple-charger-20w-3.jpg\n/assets/img/products/apple-charger-20w-4.jpg",
                20, "490000", "360000", 35, 6));
        list.add(new SeedSku("CAT-ACC", "CASE-MS-16PM", "Ốp lưng Silicone MagSafe Chính Hãng Apple",
                "/assets/img/products/magsafe-case-16pm-1.jpg",
                "/assets/img/products/magsafe-case-16pm-2.jpg\n/assets/img/products/magsafe-case-16pm-3.jpg\n/assets/img/products/magsafe-case-16pm-4.jpg",
                15, "1290000", "980000", 18, 6));

        // 11..25: Dải sản phẩm đầy đủ từ iPhone 8 -> iPhone 18 Pro Max + iPad + MacBook + Combo (Tổng 25 SKU)
        list.add(new SeedSku("CAT-IPHONE", "IP08-64-GD", "iPhone 8 64GB Vàng Gold Chính Hãng",
                "/assets/img/products/iphone-8-1.jpg",
                "/assets/img/products/iphone-8-2.jpg\n/assets/img/products/iphone-8-3.jpg\n/assets/img/products/iphone-8-4.jpg",
                6, "4290000", "3500000", 14, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP11-128-PR", "iPhone 11 128GB Tím Pastel VN/A",
                "/assets/img/products/iphone-11-1.jpg",
                "/assets/img/products/iphone-11-2.jpg\n/assets/img/products/iphone-11-3.jpg\n/assets/img/products/iphone-11-4.jpg",
                8, "8490000", "7300000", 16, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP12-128-BL", "iPhone 12 128GB Xanh Dương VN/A",
                "/assets/img/products/iphone-12-1.jpg",
                "/assets/img/products/iphone-12-2.jpg\n/assets/img/products/iphone-12-3.jpg\n/assets/img/products/iphone-12-4.jpg",
                8, "10990000", "9500000", 15, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP13-128-MN", "iPhone 13 128GB Đêm Xanh Thẳm VN/A",
                "/assets/img/products/iphone-13-1.jpg",
                "/assets/img/products/iphone-13-2.jpg\n/assets/img/products/iphone-13-3.jpg\n/assets/img/products/iphone-13-4.jpg",
                8, "13490000", "11800000", 19, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP14-128-SL", "iPhone 14 128GB Ánh Sao VN/A",
                "/assets/img/products/iphone-14-1.jpg",
                "/assets/img/products/iphone-14-2.jpg\n/assets/img/products/iphone-14-3.jpg\n/assets/img/products/iphone-14-4.jpg",
                8, "15990000", "14100000", 13, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP16PM-512-DT", "iPhone 16 Pro Max 512GB Titan Sa Mạc",
                "/assets/img/products/iphone-16-pro-max-2.jpg",
                "/assets/img/products/iphone-16-pro-max-1.jpg\n/assets/img/products/iphone-16-pro-max-3.jpg\n/assets/img/products/iphone-16-pro-max-4.jpg\n/assets/img/products/iphone-16-pro-max-5.jpg",
                6, "37990000", "34200000", 7, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP17-AIR-256", "iPhone 17 Air 256GB Titan Xanh Băng VN/A",
                "/assets/img/products/iphone-17-air-1.jpg",
                "/assets/img/products/iphone-17-air-2.jpg\n/assets/img/products/iphone-17-air-3.jpg\n/assets/img/products/iphone-17-air-4.jpg",
                8, "25990000", "23200000", 11, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP17P-256-TS", "iPhone 17 Pro 256GB Titan Bạc VN/A",
                "/assets/img/products/iphone-17-pro-max-4.jpg",
                "/assets/img/products/iphone-17-pro-max-1.jpg\n/assets/img/products/iphone-17-pro-max-2.jpg\n/assets/img/products/iphone-17-pro-max-3.jpg\n/assets/img/products/iphone-17-pro-max-5.jpg",
                8, "31490000", "28200000", 10, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP17PM-256-TS", "iPhone 17 Pro Max 256GB Titan Bạc VN/A",
                "/assets/img/products/iphone-17-pro-max-1.jpg",
                "/assets/img/products/iphone-17-pro-max-2.jpg\n/assets/img/products/iphone-17-pro-max-3.jpg\n/assets/img/products/iphone-17-pro-max-4.jpg\n/assets/img/products/iphone-17-pro-max-5.jpg",
                6, "35990000", "32400000", 8, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP18PM-512-CB", "iPhone 18 Pro Max 512GB Titan Đen Vũ Trụ VN/A",
                "/assets/img/products/iphone-18-pro-max-1.jpg",
                "/assets/img/products/iphone-18-pro-max-2.jpg\n/assets/img/products/iphone-18-pro-max-3.jpg\n/assets/img/products/iphone-18-pro-max-4.jpg\n/assets/img/products/iphone-18-pro-max-5.jpg",
                5, "42990000", "38600000", 6, 12));
        list.add(new SeedSku("CAT-IPAD", "IPAD-PRO-M4-13", "iPad Pro M4 13 inch Wi-Fi 512GB Bạc Silver",
                "/assets/img/products/ipad-pro-m4-13-1.jpg",
                "/assets/img/products/ipad-pro-m4-13-2.jpg\n/assets/img/products/ipad-pro-m4-13-3.jpg\n/assets/img/products/ipad-pro-m4-13-4.jpg",
                5, "39990000", "35800000", 5, 12));
        list.add(new SeedSku("CAT-IPAD", "IPAD-AIR-M2-13", "iPad Air M2 13 inch Wi-Fi 256GB Ánh Sao",
                "/assets/img/products/ipad-air-m2-2.jpg",
                "/assets/img/products/ipad-air-m2-1.jpg\n/assets/img/products/ipad-air-m2-3.jpg\n/assets/img/products/ipad-air-m2-4.jpg",
                6, "22990000", "20400000", 8, 12));
        list.add(new SeedSku("CAT-MACBOOK", "MBA-M3-15", "MacBook Air M3 15 inch 16GB/512GB Ánh Sao",
                "/assets/img/products/macbook-air-m3-15-1.jpg",
                "/assets/img/products/macbook-air-m3-15-2.jpg\n/assets/img/products/macbook-air-m3-15-3.jpg\n/assets/img/products/macbook-air-m3-15-4.jpg",
                4, "34990000", "31400000", 6, 12));
        list.add(new SeedSku("CAT-MACBOOK", "MBP-M4-14", "MacBook Pro M4 14 inch 16GB/512GB Đen Không Gian",
                "/assets/img/products/macbook-pro-m4-1.jpg",
                "/assets/img/products/macbook-pro-m4-2.jpg\n/assets/img/products/macbook-pro-m4-3.jpg\n/assets/img/products/macbook-pro-m4-4.jpg",
                4, "42990000", "38800000", 5, 12));
        list.add(new SeedSku("CAT-ACC", "COMBO-CHG-CASE", "Combo Sạc nhanh Apple 20W + Ốp MagSafe Chính Hãng",
                "/assets/img/products/combo-charger-case-1.jpg",
                "/assets/img/products/combo-charger-case-2.jpg\n/assets/img/products/combo-charger-case-3.jpg\n/assets/img/products/combo-charger-case-4.jpg",
                10, "1650000", "1280000", 20, 6));
        return list;
    }

    private void ensureExtendedAppleCatalog() {
        List<Category> cats = categoryDAO.findAll("", null, null);
        if (cats == null || cats.isEmpty()) {
            return;
        }
        Map<String, Category> catByCode = new HashMap<>();
        for (Category c : cats) {
            if (c.getCode() != null) {
                catByCode.put(c.getCode().trim().toUpperCase(Locale.ROOT), c);
            }
        }

        Map<String, String> detailedSpecs = buildDetailedDescriptionsMap();
        List<SeedSku> masterCatalog = buildMaster25Catalog();
        Map<String, SeedSku> masterByCode = new LinkedHashMap<>();
        for (SeedSku sku : masterCatalog) {
            masterByCode.put(sku.code.toUpperCase(Locale.ROOT), sku);
        }

        // 1. Tự động sửa toàn bộ ảnh cũ bị lỗi / trùng lặp & nâng cấp gallery 4-5 ảnh cho các sản phẩm đang có
        List<ProductInfo> existingAll = productInfoDAO.findAll(" order by model.id asc", null, null);
        Set<String> existingCodes = new HashSet<>();
        Instant now = Instant.now();
        if (existingAll != null) {
            for (ProductInfo p : existingAll) {
                String codeKey = p.getCode() != null ? p.getCode().trim().toUpperCase(Locale.ROOT) : "";
                existingCodes.add(codeKey);
                boolean dirty = false;

                SeedSku spec = masterByCode.get(codeKey);
                if (spec != null) {
                    if (!spec.imgUrl.equals(p.getImgUrl())) {
                        p.setImgUrl(spec.imgUrl);
                        dirty = true;
                    }
                    if (!spec.galleryUrls.equals(p.getGalleryUrls())) {
                        p.setGalleryUrls(spec.galleryUrls);
                        dirty = true;
                    }
                } else {
                    // Sửa đường dẫn ảnh cũ cho các mã mở rộng cũ (IP16P-256-NT, IP16-256-UL, MBA-M3-13-512) nếu tồn tại
                    String repairedImg = repairLegacyImageUrl(p.getImgUrl());
                    if (repairedImg != null && !repairedImg.equals(p.getImgUrl())) {
                        p.setImgUrl(repairedImg);
                        dirty = true;
                    }
                    String repairedGallery = resolveDefaultGalleryUrls(p.getImgUrl());
                    if (repairedGallery != null && (p.getGalleryUrls() == null || !p.getGalleryUrls().contains("-4.jpg"))) {
                        p.setGalleryUrls(repairedGallery);
                        dirty = true;
                    }
                }

                String rich = detailedSpecs.get(codeKey);
                if (rich != null && (p.getDescription() == null || p.getDescription().length() < 220)) {
                    p.setDescription(rich);
                    dirty = true;
                }
                if (dirty) {
                    p.setUpdateDate(now);
                    productInfoDAO.update(p);
                }
            }
        }

        // 2. Tự động tạo các mã còn thiếu trong bộ 25 sản phẩm Apple (từ iPhone 8 -> iPhone 18 Pro Max, iPad, MacBook, Phụ kiện)
        for (SeedSku sku : masterCatalog) {
            Category cate = catByCode.getOrDefault(sku.catCode, cats.get(0));
            createProductIfMissing(existingCodes, cate, sku.code, sku.name,
                    detailedSpecs.getOrDefault(sku.code.toUpperCase(Locale.ROOT), sku.name),
                    sku.imgUrl, sku.galleryUrls, sku.minStock, sku.sellPrice, sku.costPrice,
                    sku.initialQty, sku.warrantyMonths, now);
        }
    }

    private String repairLegacyImageUrl(String oldUrl) {
        if (oldUrl == null || !oldUrl.startsWith("/assets/img/products/") || !oldUrl.endsWith(".jpg")) {
            return oldUrl;
        }
        String base = oldUrl.substring(0, oldUrl.length() - 4);
        if (base.endsWith("-1") || base.endsWith("-2") || base.endsWith("-3") || base.endsWith("-4") || base.endsWith("-5")) {
            return oldUrl;
        }
        return base + "-1.jpg";
    }

    private void createProductIfMissing(Set<String> existingCodes,
                                        Category cate,
                                        String code,
                                        String name,
                                        String description,
                                        String imgUrl,
                                        String galleryUrls,
                                        int minStock,
                                        BigDecimal sellPrice,
                                        BigDecimal costPrice,
                                        int initialQty,
                                        int warrantyMonths,
                                        Instant now) {
        if (existingCodes.contains(code.toUpperCase(Locale.ROOT))) {
            return;
        }
        ProductInfo p = new ProductInfo();
        p.setCate(cate);
        p.setCode(code);
        p.setName(name);
        p.setDescription(description);
        p.setImgUrl(imgUrl);
        p.setGalleryUrls(galleryUrls);
        p.setMinStock(minStock);
        p.setSellPrice(sellPrice);
        p.setWarrantyMonths(warrantyMonths);
        p.setActiveFlag(1);
        p.setCreateDate(now);
        p.setUpdateDate(now);
        productInfoDAO.save(p);

        ProductInStock stock = new ProductInStock();
        stock.setProduct(p);
        stock.setQty(initialQty);
        stock.setPrice(costPrice);
        stock.setActiveFlag(1);
        stock.setCreateDate(now);
        stock.setUpdateDate(now);
        productInStockDAO.save(stock);

        existingCodes.add(code.toUpperCase(Locale.ROOT));
        log.info("Auto-seeded extended Apple SKU code={} qty={}", code, initialQty);
    }

    private Map<String, String> buildDetailedDescriptionsMap() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("IP16PM-256-DT",
                "Flagship cao cấp nhất của Apple với khung viền Titan Cấp 5 siêu bền, màu Titan Sa Mạc sang trọng, hiệu năng chip A18 Pro 3nm vượt trội và thời lượng pin dài nhất lịch sử iPhone.\n"
                + "- Màn hình: 6.9 inch Super Retina XDR OLED, ProMotion 120Hz, Always-On Display, độ sáng đỉnh 2000 nit\n"
                + "- Chip xử lý: Apple A18 Pro (6 nhân CPU, 6 nhân GPU, 16 nhân Neural Engine) tối ưu Apple Intelligence\n"
                + "- Bộ nhớ: 256GB NVMe tốc độ cao, RAM 8GB đa nhiệm mượt mà\n"
                + "- Hệ thống Camera: 48MP Fusion + 48MP Ultra Wide + 12MP Telephoto 5x, nút Camera Control cảm ứng lực, quay 4K 120fps Dolby Vision\n"
                + "- Pin & Sạc: Xem video đến 33 giờ, cổng USB-C chuẩn USB 3 (10Gb/s), sạc nhanh MagSafe 25W\n"
                + "- Chống nước & Bảo hành: Chuẩn IP68, hàng chính hãng VN/A nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Trong hộp gồm: Máy iPhone 16 Pro Max nguyên seal, cáp sạc USB-C bện dù dài 1m, que lấy SIM và tài liệu hướng dẫn. Hỗ trợ cài đặt & chuyển dữ liệu miễn phí 1-1.");

        map.put("IP16PM-512-DT",
                "Phiên bản dung lượng lớn 512GB dành riêng cho nhà sáng tạo nội dung quay video ProRes 4K 120fps, chụp ảnh ProRAW 48MP và lưu trữ hàng chục nghìn ảnh chất lượng cao không lo đầy bộ nhớ.\n"
                + "- Màn hình: 6.9 inch Super Retina XDR OLED viền siêu mỏng, tần số quét thích ứng 1–120Hz ProMotion\n"
                + "- Chip xử lý: Apple A18 Pro 3nm thế hệ 2, hỗ trợ Ray Tracing phần cứng cho game AAA\n"
                + "- Bộ nhớ: 512GB dung lượng cực rộng, RAM 8GB\n"
                + "- Hệ thống Camera: Cụm 3 camera Pro 48MP + Tele 5x Tetraprism, 4 micro chuẩn phòng thu thu âm không gian\n"
                + "- Pin & Kết nối: Pin đến 33 giờ phát video, Wi-Fi 7, 5G tốc độ cao, USB-C 10Gb/s xuất thẳng ổ cứng ngoài\n"
                + "- Chính hãng VN/A: Nguyên seal hộp, kích hoạt bảo hành điện tử 12 tháng tại trung tâm ủy quyền Apple\n"
                + "Trong hộp gồm: iPhone 16 Pro Max 512GB, cáp USB-C bện dù chính hãng và đầy đủ phụ kiện tiêu chuẩn Apple.");

        map.put("IP16P-128-NT",
                "Sức mạnh trọn vẹn của dòng Pro trong thiết kế gọn gàng dễ cầm nắm bằng một tay. Khung viền Titan Tự Nhiên hoàn thiện phun cát tinh tế kết hợp nút Camera Control chuyên nghiệp.\n"
                + "- Màn hình: 6.3 inch Super Retina XDR OLED, ProMotion 120Hz, kính Ceramic Shield thế hệ mới cứng gấp 2 lần\n"
                + "- Chip xử lý: Apple A18 Pro 3nm, xử lý đồ họa và AI trên thiết bị cực nhanh\n"
                + "- Bộ nhớ: 128GB lưu trữ tiêu chuẩn, RAM 8GB\n"
                + "- Hệ thống Camera: 48MP Fusion + 48MP góc siêu rộng Macro + Telephoto 5x zoom quang học (lần đầu có trên bản Pro 6.3 inch)\n"
                + "- Pin & Sạc: Xem video đến 27 giờ, sạc nhanh USB-C 20W+ (50% trong 30 phút), MagSafe 25W\n"
                + "- Độ bền & Bảo hành: Kháng nước bụi IP68, hàng VN/A chính hãng bảo hành điện tử 12 tháng\n"
                + "Trong hộp gồm: iPhone 16 Pro 128GB, cáp USB-C bện dù 1m và sách hướng dẫn sử dụng.");

        map.put("IP16P-256-NT",
                "Lựa chọn cân bằng hoàn hảo nhất dòng iPhone 16 Pro với không gian lưu trữ 256GB thoải mái quay 4K 120fps, thiết kế gọn nhẹ Titan Tự Nhiên đẳng cấp và cụm camera Tele 5x sắc nét.\n"
                + "- Màn hình: 6.3 inch Super Retina XDR OLED 120Hz ProMotion, Always-On Display, Dynamic Island\n"
                + "- Chip xử lý: Apple A18 Pro 3nm hiệu năng đỉnh cao, tiết kiệm điện năng vượt trội\n"
                + "- Bộ nhớ: 256GB thoải mái cài đặt ứng dụng, game nặng và lưu trữ video 4K\n"
                + "- Hệ thống Camera: Camera chính 48MP Fusion, Ultra Wide 48MP, Telephoto 5x, hỗ trợ Photographic Styles thế hệ mới\n"
                + "- Pin & Cổng kết nối: USB-C tốc độ 10Gb/s, Wi-Fi 7, sạc không dây Qi2 & MagSafe 25W\n"
                + "- Bảo hành: Chính hãng Apple Việt Nam (VN/A), bảo hành điện tử 12 tháng theo mã đơn\n"
                + "Trong hộp gồm: Máy nguyên seal, cáp sạc USB-C bện dù chính hãng Apple.");

        map.put("IP16-128-UL",
                "Thiết kế mặt lưng kính pha màu Xanh Lưu Ly (Ultramarine) cực kỳ trẻ trung và nổi bật. Nâng cấp vượt bậc lên chip A18 3nm, nút Tác vụ (Action Button) và nút Camera Control tiện lợi.\n"
                + "- Màn hình: 6.1 inch Super Retina XDR OLED, độ sáng tối đa 2000 nit ngoài trời, Dynamic Island thông minh\n"
                + "- Chip xử lý: Apple A18 3nm (nhanh hơn 30% CPU so với iPhone 15), hỗ trợ đầy đủ Apple Intelligence\n"
                + "- Bộ nhớ: 128GB, RAM 8GB mượt mà nhiều năm\n"
                + "- Hệ thống Camera: Cụm camera dọc 48MP Fusion (hỗ trợ Tele 2x quang học) + 12MP Ultra Wide chụp Macro & quay Video Không Gian\n"
                + "- Pin & Sạc: Thời lượng xem video lên đến 22 giờ, cổng USB-C, sạc không dây MagSafe 25W\n"
                + "- Độ bền: Khung nhôm chuẩn hàng không vũ trụ, kháng nước IP68, bảo hành 12 tháng VN/A\n"
                + "Trong hộp gồm: iPhone 16 128GB nguyên seal và cáp sạc USB-C bện dù chính hãng.");

        map.put("IP16-256-UL",
                "Phiên bản iPhone 16 dung lượng 256GB màu Xanh Lưu Ly bán chạy nhất cho người dùng thích chụp ảnh du lịch, quay vlog hàng ngày trong thân máy siêu nhẹ chỉ 170g.\n"
                + "- Màn hình: 6.1 inch Super Retina XDR OLED sắc nét, phủ Ceramic Shield chống trầy vượt trội\n"
                + "- Chip xử lý: Apple A18 3nm 5 nhân GPU, chiến mượt các tựa game đồ họa cao\n"
                + "- Bộ nhớ: 256GB gấp đôi dung lượng lưu trữ ảnh/video, RAM 8GB\n"
                + "- Hệ thống Camera: 48MP Fusion + 12MP Ultra Wide lấy nét tự động chụp cận cảnh Macro, nút Camera Control\n"
                + "- Pin & Kết nối: Xem video tới 22 giờ, Wi-Fi 7, 5G, eSIM + Nano SIM tiện lợi\n"
                + "- Bảo hành: Chính hãng VN/A nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Trong hộp gồm: iPhone 16 256GB, cáp USB-C bện dù 1m và hướng dẫn sử dụng.");

        map.put("IP15PM-256-BT",
                "Mẫu flagship khung Titan Xanh biểu tượng với trọng lượng nhẹ hơn đáng kể so với thế hệ thép, chip A17 Pro mạnh mẽ và camera zoom quang 5x ấn tượng ở mức giá tối ưu.\n"
                + "- Màn hình: 6.7 inch Super Retina XDR OLED, ProMotion 120Hz mượt mà, Dynamic Island\n"
                + "- Chip xử lý: Apple A17 Pro 3nm (6 nhân GPU hỗ trợ Ray Tracing)\n"
                + "- Bộ nhớ: 256GB tiêu chuẩn cao cấp, RAM 8GB\n"
                + "- Hệ thống Camera: 48MP chính + 12MP góc rộng + 12MP Telephoto 5x (tiêu cự 120mm)\n"
                + "- Pin & Sạc: Xem video lên đến 29 giờ, cổng USB-C chuẩn USB 3 tốc độ cao, nút Action Button\n"
                + "- Bảo hành: Chính hãng Apple VN/A, bảo hành điện tử 12 tháng\n"
                + "Trong hộp gồm: iPhone 15 Pro Max 256GB nguyên seal và cáp USB-C bện dù chính hãng.");

        map.put("IP15-128-PK",
                "Chiếc iPhone màu Hồng Pastel nhẹ nhàng được yêu thích nhất với mặt lưng kính nhám chống bám vân tay, Dynamic Island trực quan và camera 48MP sắc nét trong tầm giá dưới 20 triệu.\n"
                + "- Màn hình: 6.1 inch Super Retina XDR OLED, độ sáng ngoài trời 2000 nit, viền bo cong mềm mại\n"
                + "- Chip xử lý: Apple A16 Bionic 5 nhân GPU ổn định, tiết kiệm pin\n"
                + "- Bộ nhớ: 128GB, RAM 6GB\n"
                + "- Hệ thống Camera: Camera chính 48MP hỗ trợ zoom quang học 2x và chế độ Chân dung thế hệ mới tự lấy nét\n"
                + "- Pin & Sạc: Xem video đến 20 giờ, cổng sạc USB-C dùng chung cáp với iPad và MacBook\n"
                + "- Bảo hành: Hàng VN/A nguyên seal, bảo hành điện tử chính hãng 12 tháng\n"
                + "Trong hộp gồm: iPhone 15 128GB Hồng Pastel và cáp sạc USB-C bện dù.");

        map.put("IPAD-PRO-M4",
                "Tuyệt tác máy tính bảng mỏng nhất lịch sử Apple (chỉ 5.3mm) trang bị màn hình Tandem OLED Ultra Retina XDR đẹp nhất thế giới và sức mạnh đột phá từ con chip Apple M4.\n"
                + "- Màn hình: 11 inch Ultra Retina XDR Tandem OLED, ProMotion 120Hz, độ sáng đỉnh HDR 1600 nit\n"
                + "- Chip xử lý: Apple M4 (9-core CPU, 10-core GPU, 16-core Neural Engine) dựng phim 4K và vẽ 3D siêu mượt\n"
                + "- Bộ nhớ: 256GB lưu trữ chuẩn Pro, RAM 8GB\n"
                + "- Camera & Âm thanh: Camera 12MP + cảm biến LiDAR, camera trước ngang Center Stage, 4 loa stereo sống động\n"
                + "- Phụ kiện tương thích: Hỗ trợ Apple Pencil Pro (phản hồi xúc giác, xoay bút) và Magic Keyboard nhôm mới\n"
                + "- Kết nối & Bảo hành: Cổng Thunderbolt / USB 4 (40Gb/s), Wi-Fi 6E, bảo hành chính hãng 12 tháng\n"
                + "Trong hộp gồm: iPad Pro M4 11 inch, cáp sạc USB-C bện dù 1m và củ sạc nhanh Apple 20W.");

        map.put("IPAD-PRO-M4-13",
                "Trạm làm việc di động đỉnh cao với màn hình lớn 13 inch Tandem OLED siêu mỏng chỉ 5.1mm, dung lượng 512GB cực rộng dành cho designer, kiến trúc sư và biên tập video chuyên nghiệp.\n"
                + "- Màn hình: 13 inch Ultra Retina XDR Tandem OLED tỷ lệ tương phản 2.000.000:1, chuẩn màu P3 chuyên nghiệp\n"
                + "- Chip xử lý: Apple M4 hiệu năng ngang laptop cao cấp, tăng tốc phần cứng ProRes và AV1\n"
                + "- Bộ nhớ: 512GB SSD tốc độ cao, RAM 8GB\n"
                + "- Trọng lượng & Độ mỏng: Mỏng kỷ lục 5.1mm, nhẹ chỉ 579g dễ dàng mang theo mọi nơi\n"
                + "- Kết nối: Thunderbolt / USB 4 xuất màn hình rời 6K, Wi-Fi 6E, Face ID bảo mật\n"
                + "- Bảo hành: Hàng chính hãng Apple ZA/A – VN/A, bảo hành điện tử 12 tháng\n"
                + "Trong hộp gồm: iPad Pro M4 13 inch 512GB, cáp USB-C bện dù và bộ tiếp hợp nguồn 20W chính hãng.");

        map.put("IPAD-AIR-M2",
                "Chiếc iPad quốc dân dành cho sinh viên, dân văn phòng và sáng tạo nội dung với chip Apple M2 mạnh mẽ, thiết kế nhôm nguyên khối màu Ánh Sao thanh lịch và mức giá cực kỳ dễ tiếp cận.\n"
                + "- Màn hình: 11 inch Liquid Retina IPS sắc nét, phủ chống chói, True Tone bảo vệ mắt khi học tập lâu\n"
                + "- Chip xử lý: Apple M2 (8-core CPU, 9-core GPU), RAM 8GB chạy mượt GoodNotes, Canva, LumaFusion\n"
                + "- Bộ nhớ: 128GB (nâng gấp đôi so với đời trước)\n"
                + "- Camera & Bảo mật: Camera trước 12MP đặt cạnh ngang tối ưu gọi Zoom/Meet, cảm biến vân tay Touch ID trên nút nguồn\n"
                + "- Phụ kiện hỗ trợ: Tương thích hoàn hảo Apple Pencil Pro, Apple Pencil USB-C và Magic Keyboard\n"
                + "- Pin & Bảo hành: Pin dùng liên tục 10 giờ, cổng USB-C 10Gb/s, bảo hành chính hãng 12 tháng\n"
                + "Trong hộp gồm: iPad Air M2 11 inch, cáp sạc USB-C bện dù 1m và củ sạc 20W chính hãng.");

        map.put("IPAD-AIR-M2-13",
                "Không gian hiển thị rộng hơn 30% so với bản 11 inch giúp chia đôi màn hình học tập, ghi chú PDF và xử lý bảng tính cực kỳ thoải mái mà giá tiết kiệm hơn nhiều so với dòng Pro.\n"
                + "- Màn hình: 13 inch Liquid Retina rộng rãi, độ sáng 600 nit, dải màu rộng P3\n"
                + "- Chip xử lý: Apple M2 8 nhân CPU + 9 nhân GPU, RAM 8GB đa nhiệm Stage Manager mượt mà\n"
                + "- Bộ nhớ: 256GB rộng rãi lưu trữ tài liệu, video bài giảng và file thiết kế\n"
                + "- Âm thanh: Hệ thống loa stereo nằm ngang với âm trầm tăng gấp đôi so với bản 11 inch\n"
                + "- Kết nối: Wi-Fi 6E tốc độ cao, cổng USB-C hỗ trợ xuất màn hình ngoài 6K\n"
                + "- Bảo hành: Chính hãng Apple nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Trong hộp gồm: iPad Air M2 13 inch 256GB, cáp USB-C bện dù và củ sạc Apple 20W.");

        map.put("MBA-M3-13",
                "Chiếc laptop mỏng nhẹ số 1 cho lập trình viên, sinh viên và doanh nhân: thiết kế không quạt tản nhiệt im lặng tuyệt đối, nâng cấp sẵn 16GB RAM tiêu chuẩn và thời lượng pin bền bỉ cả ngày.\n"
                + "- Màn hình: 13.6 inch Liquid Retina (2560 × 1664), 1 tỷ màu, độ sáng 500 nit, True Tone\n"
                + "- Chip xử lý: Apple M3 3nm (8-core CPU, 8-core GPU, 16-core Neural Engine)\n"
                + "- RAM & Ổ cứng: 16GB Unified Memory đa nhiệm mượt IntelliJ / Docker / Chrome + 256GB SSD\n"
                + "- Thiết kế & Cổng: Màu Đêm Xanh Thẳm (Midnight) mỏng 1.13cm, nặng 1.24kg, MagSafe 3 + 2 cổng Thunderbolt / USB 4\n"
                + "- Pin & Kết nối: Thời lượng pin đến 18 giờ, Wi-Fi 6E, hỗ trợ xuất tối đa 2 màn hình rời khi gập máy\n"
                + "- Bảo hành: Hàng chính hãng Apple Việt Nam (SA/A), bảo hành điện tử 12 tháng\n"
                + "Trong hộp gồm: MacBook Air M3 13 inch, cáp USB-C sang MagSafe 3 đồng màu 2m và củ sạc USB-C 30W.");

        map.put("MBA-M3-13-512",
                "Phiên bản nâng cấp SSD 512GB tốc độ đọc/ghi kép kết hợp GPU 10 nhân và RAM 16GB — cấu hình chuẩn mực cho lập trình Full-Stack, chỉnh sửa ảnh Lightroom/Photoshop và làm việc di động lâu dài.\n"
                + "- Màn hình: 13.6 inch Liquid Retina sắc nét, camera FaceTime HD 1080p và 3 micro lọc ồn\n"
                + "- Chip xử lý: Apple M3 bản đầy đủ (8-core CPU, 10-core GPU mạnh mẽ hơn)\n"
                + "- RAM & Ổ cứng: 16GB Unified Memory + 512GB SSD NVMe băng thông cao\n"
                + "- Bàn phím & Âm thanh: Magic Keyboard đèn nền kèm Touch ID, hệ thống 4 loa hỗ trợ Spatial Audio\n"
                + "- Pin & Sạc: Pin 18 giờ, kèm củ sạc kép Apple 35W Dual USB-C sạc cùng lúc cả MacBook và iPhone\n"
                + "- Bảo hành: Chính hãng Apple SA/A nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Trong hộp gồm: MacBook Air M3 13 inch 16GB/512GB, cáp MagSafe 3 bện dù 2m và củ sạc kép 35W.");

        map.put("MBA-M3-15",
                "Trải nghiệm màn hình lớn 15.3 inch siêu rộng để mở song song 2 cửa sổ code / tài liệu trong thân máy siêu mỏng chỉ 1.15cm và hệ thống 6 loa có loa trầm khử lực cực đã.\n"
                + "- Màn hình: 15.3 inch Liquid Retina (2880 × 1864), 500 nit, không gian làm việc cực kỳ thoải mái\n"
                + "- Chip xử lý: Apple M3 3nm (8-core CPU, 10-core GPU) xử lý êm ái không tiếng ồn quạt\n"
                + "- RAM & Ổ cứng: 16GB RAM tiêu chuẩn + 512GB SSD tốc độ cao\n"
                + "- Âm thanh & Trọng lượng: 6 loa Spatial Audio sống động, nặng chỉ 1.51kg, mỏng 1.15cm\n"
                + "- Pin & Cổng kết nối: Pin tới 18 giờ, sạc nhanh MagSafe 3, 2 cổng Thunderbolt / USB 4, jack 3.5mm trợ kháng cao\n"
                + "- Bảo hành: Hàng chính hãng Apple SA/A, bảo hành điện tử 12 tháng toàn quốc\n"
                + "Trong hộp gồm: MacBook Air M3 15 inch 16GB/512GB, cáp MagSafe 3 2m và củ sạc kép Apple 35W.");

        map.put("CHG-20W-USBC",
                "Bộ tiếp hợp nguồn USB-C 20W chính hãng Apple giúp sạc nhanh, ổn định và bảo vệ tối đa tuổi thọ pin cho iPhone, iPad, Apple Watch và AirPods.\n"
                + "- Công suất đầu ra: 20W chuẩn USB-C Power Delivery (PD) — sạc 50% pin iPhone chỉ trong 30 phút\n"
                + "- An toàn điện áp: Chip kiểm soát dòng điện chính hãng Apple chống quá nhiệt, chống rò điện và loạn cảm ứng\n"
                + "- Tương thích rộng: iPhone 8 đến iPhone 16 Pro Max, toàn bộ dòng iPad Air / iPad Pro và đế sạc MagSafe\n"
                + "- Thiết kế: Nhỏ gọn, hoàn thiện nhựa bóng trắng đặc trưng, chân cắm chuẩn Việt Nam chắc chắn\n"
                + "- Bảo hành: Chính hãng Apple VN/A, bảo hành đổi mới điện tử 6 tháng theo mã đơn hàng\n"
                + "Lưu ý: Hộp chứa 1 củ sạc nhanh Apple 20W USB-C nguyên seal (chưa bao gồm dây cáp sạc).");

        map.put("CASE-MS-16PM",
                "Ốp lưng Silicone MagSafe chính hãng do Apple thiết kế riêng cho iPhone 16 Pro Max, mang lại cảm giác cầm mềm mịn như lụa, bảo vệ toàn diện và tương thích cảm ứng nút Camera Control.\n"
                + "- Chất liệu bề mặt: Silicone cao cấp (55% tái chế) mịn tay, chống trơn trượt và hạn chế bám bẩn\n"
                + "- Lớp lót bên trong: Vải sợi nhỏ Microfiber êm ái ôm sát máy, chống trầy xước khung Titan & mặt lưng kính\n"
                + "- Nút Camera Control: Tích hợp mặt kính sapphire dẫn truyền cảm ứng trượt/nhấn chính xác 100%\n"
                + "- Công nghệ MagSafe: Vòng nam châm căn chỉnh chuẩn xác, hít chắc ví MagSafe và sạc không dây nhanh 25W\n"
                + "- Bảo hành: Phụ kiện Apple chính hãng nguyên hộp, bảo hành điện tử 6 tháng\n"
                + "Trong hộp gồm: 1 Ốp lưng Silicone MagSafe chính hãng dành riêng cho iPhone 16 Pro Max.");

        map.put("IP08-64-GD",
                "Biểu tượng thiết kế kinh điển nhỏ gọn với mặt lưng kính Vàng Gold sang trọng, nút Home Touch ID siêu nhạy và khả năng hỗ trợ sạc không dây tiện lợi cho nhu cầu liên lạc ổn định.\n"
                + "- Màn hình: 4.7 inch Retina HD True Tone sắc nét, dễ dàng thao tác bằng một tay\n"
                + "- Chip xử lý: Apple A11 Bionic 6 nhân ổn định cho các tác vụ nghe gọi, mạng xã hội, học tập\n"
                + "- Bộ nhớ: 64GB tiêu chuẩn, bảo mật vân tay Touch ID thế hệ 2\n"
                + "- Hệ thống Camera: Camera sau 12MP chống rung quang học OIS, quay video 4K 60fps\n"
                + "- Kháng nước & Sạc: Chuẩn IP67, hỗ trợ sạc nhanh PD và sạc không dây chuẩn Qi\n"
                + "- Bảo hành: Kiểm định kỹ thuật toàn diện, bảo hành điện tử 12 tháng tại Inventory Pro Store\n"
                + "Trong hộp gồm: iPhone 8 64GB Vàng Gold, cáp sạc chính hãng, que lấy SIM và phiếu bảo hành điện tử.");

        map.put("IP11-128-PR",
                "Chiếc iPhone quốc dân màu Tím Pastel trẻ trung được săn đón nhất tầm giá dưới 10 triệu với cụm camera kép góc siêu rộng, Face ID siêu nhạy và thời lượng pin ấn tượng.\n"
                + "- Màn hình: 6.1 inch Liquid Retina HD IPS hiển thị trung thực, True Tone dịu mắt\n"
                + "- Chip xử lý: Apple A13 Bionic mạnh mẽ, cân mượt mọi ứng dụng hàng ngày và giải trí\n"
                + "- Bộ nhớ: 128GB rộng rãi thoải mái lưu ảnh và ứng dụng\n"
                + "- Hệ thống Camera: Camera kép 12MP (Chính + Góc siêu rộng 120°), hỗ trợ Night Mode chụp đêm sáng rõ\n"
                + "- Pin & Độ bền: Kháng nước bụi IP68, hỗ trợ sạc nhanh 20W và sạc không dây\n"
                + "- Bảo hành: Chính hãng VN/A, kích hoạt bảo hành điện tử 12 tháng theo mã đơn\n"
                + "Trong hộp gồm: iPhone 11 128GB Tím Pastel, cáp sạc chính hãng và hướng dẫn sử dụng.");

        map.put("IP12-128-BL",
                "Bước ngoặt thiết kế viền vuông vức hiện đại kết hợp màn hình OLED Super Retina XDR sắc nét, hỗ trợ kết nối 5G tốc độ cao và hệ sinh thái hít nam châm MagSafe.\n"
                + "- Màn hình: 6.1 inch Super Retina XDR OLED, phủ kính Ceramic Shield siêu bền\n"
                + "- Chip xử lý: Apple A14 Bionic 5nm tiết kiệm pin, xử lý mượt tác vụ chỉnh ảnh và game\n"
                + "- Bộ nhớ: 128GB chuẩn cao cấp, RAM 4GB\n"
                + "- Hệ thống Camera: Cụm camera kép 12MP hỗ trợ Deep Fusion, Night Mode và quay Dolby Vision HDR\n"
                + "- Kết nối & Sạc: 5G tốc độ cao, sạc không dây MagSafe 15W, chuẩn kháng nước IP68\n"
                + "- Bảo hành: Hàng chính hãng Apple VN/A, bảo hành điện tử 12 tháng\n"
                + "Trong hộp gồm: iPhone 12 128GB Xanh Dương nguyên seal và cáp sạc chính hãng.");

        map.put("IP13-128-MN",
                "Mẫu iPhone bán chạy hàng đầu phân khúc tầm trung với màu Đêm Xanh Thẳm lịch lãm, camera đặt chéo tích hợp chống rung cảm biến Sensor-Shift và thời lượng pin vượt trội.\n"
                + "- Màn hình: 6.1 inch Super Retina XDR OLED độ sáng 1200 nit, tai thỏ thu gọn 20%\n"
                + "- Chip xử lý: Apple A15 Bionic 5nm hiệu năng bền bỉ nhiều năm\n"
                + "- Bộ nhớ: 128GB tiêu chuẩn, vận hành mượt iOS mới nhất\n"
                + "- Hệ thống Camera: Camera kép 12MP đặt chéo cảm biến lớn thu sáng hơn 47%, quay Chế độ Điện ảnh (Cinematic Mode)\n"
                + "- Pin & Sạc: Thời lượng xem video lên đến 19 giờ, hỗ trợ MagSafe & sạc nhanh 20W\n"
                + "- Bảo hành: Chính hãng Apple VN/A, bảo hành điện tử 12 tháng theo mã đơn\n"
                + "Trong hộp gồm: iPhone 13 128GB Đêm Xanh Thẳm, cáp sạc và tài liệu hướng dẫn.");

        map.put("IP14-128-SL",
                "Nâng cấp toàn diện RAM 6GB, GPU 5 nhân và tính năng Photonic Engine chụp thiếu sáng sắc nét trong thân máy màu Ánh Sao thanh lịch và siêu nhẹ.\n"
                + "- Màn hình: 6.1 inch Super Retina XDR OLED, kính Ceramic Shield chống va đập\n"
                + "- Chip xử lý: Apple A15 Bionic phiên bản 5 nhân GPU mạnh mẽ, RAM 6GB đa nhiệm vượt trội\n"
                + "- Bộ nhớ: 128GB tốc độ cao\n"
                + "- Hệ thống Camera: Camera kép 12MP tích hợp Photonic Engine & Action Mode chống rung hành động siêu mượt\n"
                + "- An toàn & Pin: Phát hiện va chạm (Crash Detection), xem video tới 20 giờ, kháng nước IP68\n"
                + "- Bảo hành: Hàng VN/A chính hãng nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Trong hộp gồm: iPhone 14 128GB Ánh Sao và cáp sạc chính hãng Apple.");

        map.put("IP17-AIR-256",
                "Chiếc iPhone mỏng nhất từng được tạo ra với khung hợp kim Titan – Nhôm siêu nhẹ màu Xanh Băng, màn hình OLED 120Hz ProMotion mượt mà và chip Apple A19 thế hệ mới.\n"
                + "- Màn hình: 6.6 inch Super Retina XDR OLED ProMotion 120Hz, viền siêu mỏng, độ sáng 2500 nit\n"
                + "- Chip xử lý: Apple A19 3nm tối ưu toàn diện Apple Intelligence thế hệ mới, RAM 12GB\n"
                + "- Bộ nhớ: 256GB NVMe tốc độ cao\n"
                + "- Hệ thống Camera: Cụm camera 48MP Fusion tích hợp zoom quang học 2x và camera selfie 24MP sắc nét\n"
                + "- Thiết kế & Pin: Thân máy siêu mỏng nhẹ thanh thoát, cổng USB-C, sạc nhanh MagSafe thế hệ mới\n"
                + "- Bảo hành: Hàng chính hãng Apple VN/A nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Trong hộp gồm: iPhone 17 Air 256GB Xanh Băng và cáp sạc USB-C bện dù chính hãng.");

        map.put("IP17P-256-TS",
                "Thiết kế khung nguyên khối Titan Bạc kết hợp cụm camera ngang đặc trưng hoàn toàn mới, chip Apple A19 Pro 3nm tản nhiệt buồng hơi và hệ thống 3 camera 48MP đồng bộ.\n"
                + "- Màn hình: 6.3 inch Super Retina XDR OLED ProMotion 120Hz, lớp phủ chống phản chiếu thế hệ mới\n"
                + "- Chip xử lý: Apple A19 Pro 3nm hiệu năng vượt trội, RAM 12GB hỗ trợ AI cục bộ mượt mà\n"
                + "- Bộ nhớ: 256GB chuẩn Pro cho quay video 4K ProRes\n"
                + "- Hệ thống Camera: Bộ 3 camera 48MP (Chính + Siêu rộng + Telephoto 5x 48MP) zoom sắc nét mọi tiêu cự\n"
                + "- Pin & Kết nối: Tản nhiệt buồng hơi mát mẻ, Wi-Fi 7, USB-C 10Gb/s, sạc nhanh 35W\n"
                + "- Bảo hành: Chính hãng Apple VN/A nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Trong hộp gồm: iPhone 17 Pro 256GB Titan Bạc và cáp sạc USB-C bện dù chính hãng.");

        map.put("IP17PM-256-TS",
                "Đỉnh cao nhiếp ảnh và hiệu năng với màn hình cực đại 6.9 inch, cụm 3 camera 48MP toàn dải tiêu cự, khung Titan Bạc sang trọng và viên pin lớn nhất dòng 17 series.\n"
                + "- Màn hình: 6.9 inch Super Retina XDR OLED ProMotion 1–120Hz, độ sáng đỉnh 2600 nit chống chói\n"
                + "- Chip xử lý: Apple A19 Pro 3nm, 12GB RAM, tản nhiệt buồng hơi Vapor Chamber chơi game & dựng phim cực mát\n"
                + "- Bộ nhớ: 256GB tốc độ cao\n"
                + "- Hệ thống Camera: 48MP Fusion + 48MP Ultra Wide + 48MP Telephoto zoom quang học 5x–8x, camera trước 24MP\n"
                + "- Pin & Sạc: Thời lượng xem video lên đến 36 giờ, sạc nhanh USB-C & MagSafe 25W+\n"
                + "- Bảo hành: Hàng chính hãng Apple VN/A nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Trong hộp gồm: iPhone 17 Pro Max 256GB Titan Bạc, cáp USB-C bện dù 1m và hướng dẫn sử dụng.");

        map.put("IP18PM-512-CB",
                "Siêu phẩm đầu bảng tương lai iPhone 18 Pro Max phiên bản Titan Đen Vũ Trụ 512GB: chip Apple A20 Pro tiến trình 2nm đột phá, camera khẩu độ biến thiên cơ học và màn hình tràn viền đỉnh cao.\n"
                + "- Màn hình: 6.9 inch Tandem OLED LTPO ProMotion 120Hz viền siêu mảnh, độ sáng đỉnh 3000 nit\n"
                + "- Chip xử lý: Apple A20 Pro 2nm đột phá hiệu năng & tiết kiệm điện, RAM 12GB tối ưu Apple Intelligence Pro\n"
                + "- Bộ nhớ: 512GB NVMe tốc độ siêu cao thoải mái quay ProRes 8K / 4K 120fps\n"
                + "- Hệ thống Camera: 48MP khẩu độ biến thiên cơ học + 48MP Ultra Wide + 48MP Periscope Telephoto zoom siêu xa\n"
                + "- Pin & Công nghệ: Pin công nghệ Silicon-Carbon dung lượng lớn tới 39 giờ xem video, Wi-Fi 7, 5G Advance, IP68\n"
                + "- Bảo hành: Chính hãng Apple VN/A nguyên seal, bảo hành VIP điện tử 12 tháng 1 đổi 1\n"
                + "Trong hộp gồm: iPhone 18 Pro Max 512GB Titan Đen Vũ Trụ, cáp USB-C bện dù đen chính hãng và tài liệu hướng dẫn.");

        map.put("MBP-M4-14",
                "Cỗ máy hiệu năng chuyên nghiệp MacBook Pro 14 inch chip Apple M4 màu Đen Không Gian (Space Black) với màn hình Mini-LED Liquid Retina XDR 120Hz và thời lượng pin kỷ lục 24 giờ.\n"
                + "- Màn hình: 14.2 inch Liquid Retina XDR Mini-LED (3024 × 1964), ProMotion 120Hz, độ sáng HDR 1600 nit\n"
                + "- Chip xử lý: Apple M4 (10-core CPU, 10-core GPU, 16-core Neural Engine) tăng tốc Ray Tracing & AI\n"
                + "- RAM & Ổ cứng: 16GB Unified Memory băng thông 120GB/s + 512GB SSD tốc độ cao\n"
                + "- Cổng kết nối Pro: 3 cổng Thunderbolt 4, cổng HDMI xuất 8K, khe thẻ nhớ SDXC, MagSafe 3 và jack 3.5mm\n"
                + "- Pin & Âm thanh: Thời lượng pin lên đến 24 giờ, hệ thống 6 loa Force-Cancelling Spatial Audio, camera 12MP Center Stage\n"
                + "- Bảo hành: Hàng chính hãng Apple SA/A nguyên seal, bảo hành điện tử 12 tháng toàn quốc\n"
                + "Trong hộp gồm: MacBook Pro 14 inch M4 Đen Không Gian, cáp USB-C sang MagSafe 3 đen 2m và củ sạc nhanh 70W.");

        map.put("COMBO-CHG-CASE",
                "Bộ đôi phụ kiện thiết yếu khi mua iPhone 16 Pro Max — tiết kiệm ngay 160,000 ₫ so với mua lẻ, đảm bảo 100% chuẩn an toàn và tương thích hoàn hảo từ Apple.\n"
                + "- Bao gồm sản phẩm 1: Củ sạc nhanh Apple USB-C 20W Power Delivery chính hãng (sạc 50% pin trong 30 phút)\n"
                + "- Bao gồm sản phẩm 2: Ốp lưng Silicone MagSafe iPhone 16 Pro Max lót Microfiber chống trầy, hỗ trợ nút Camera Control\n"
                + "- Lợi ích combo: Tiết kiệm trực tiếp 160,000 ₫ và vẫn được cộng dồn áp thêm mã Voucher tại Giỏ hàng\n"
                + "- Cam kết chất lượng: 100% phụ kiện chính hãng Apple nguyên seal hộp, nói không với hàng trôi nổi\n"
                + "- Bảo hành: Bảo hành điện tử chính hãng 6 tháng theo mã đơn hàng xuất kho\n"
                + "Phù hợp mua kèm ngay khi đặt iPhone 16 Pro Max để sử dụng trọn bộ an tâm từ ngày đầu tiên.");
        return map;
    }

    private List<ProductInfo> ensureProductSellPrices() {
        List<ProductInfo> products = productInfoDAO.findAll(" order by model.id asc", null, null);
        if (products == null || products.isEmpty()) {
            return List.of();
        }
        List<ProductInStock> stocks = productInStockDAO.findAll("", null, null);
        Map<Integer, BigDecimal> costMap = new HashMap<>();
        if (stocks != null) {
            for (ProductInStock s : stocks) {
                if (s.getProduct() != null && s.getProduct().getId() != null && s.getPrice() != null) {
                    costMap.put(s.getProduct().getId(), s.getPrice());
                }
            }
        }

        Instant now = Instant.now();
        for (ProductInfo p : products) {
            boolean dirty = false;
            if (p.getSellPrice() == null || p.getSellPrice().compareTo(BigDecimal.ZERO) <= 0) {
                BigDecimal cost = costMap.getOrDefault(p.getId(), new BigDecimal("1000000"));
                p.setSellPrice(p.resolveSellPrice(cost));
                dirty = true;
            }
            if (p.getWarrantyMonths() == null || p.getWarrantyMonths() <= 0) {
                String lower = (p.getName() != null ? p.getName() : "").toLowerCase(Locale.ROOT);
                boolean isAccessory = lower.contains("ốp") || lower.contains("sạc") || lower.contains("cáp");
                p.setWarrantyMonths(isAccessory ? 6 : 12);
                dirty = true;
            }
            if (p.getGalleryUrls() == null || p.getGalleryUrls().isBlank()) {
                String defaultGallery = resolveDefaultGalleryUrls(p.getImgUrl());
                if (defaultGallery != null) {
                    p.setGalleryUrls(defaultGallery);
                    dirty = true;
                }
            }
            if (dirty) {
                p.setUpdateDate(now);
                productInfoDAO.update(p);
            }
        }
        return products;
    }

    private String resolveDefaultGalleryUrls(String mainImgUrl) {
        if (mainImgUrl == null || !mainImgUrl.startsWith("/assets/img/products/") || !mainImgUrl.endsWith(".jpg")) {
            return null;
        }
        String base = mainImgUrl.substring(0, mainImgUrl.length() - 4);
        if (base.endsWith("-1") || base.endsWith("-2") || base.endsWith("-3") || base.endsWith("-4") || base.endsWith("-5")) {
            base = base.substring(0, base.length() - 2);
        }
        List<String> extras = new ArrayList<>();
        for (int idx = 1; idx <= 4; idx++) {
            String candidate = base + "-" + idx + ".jpg";
            if (!candidate.equals(mainImgUrl)) {
                extras.add(candidate);
            }
        }
        if (base.endsWith("iphone-16-pro-max") || base.endsWith("iphone-15-pink")
                || base.endsWith("iphone-17-pro-max") || base.endsWith("iphone-18-pro-max")) {
            String fifth = base + "-5.jpg";
            if (!fifth.equals(mainImgUrl)) {
                extras.add(fifth);
            }
        }
        return String.join("\n", extras);
    }

    private void ensureSampleVouchers() {
        List<Voucher> existing = voucherDAO.findAllIncludingInactive("", null, null);
        Set<String> codes = new HashSet<>();
        if (existing != null) {
            for (Voucher v : existing) {
                if (v.getCode() != null) codes.add(v.getCode().trim().toUpperCase(Locale.ROOT));
            }
        }
        Instant now = Instant.now();
        LocalDate start = LocalDate.now().minusDays(7);
        LocalDate end = LocalDate.now().plusYears(1);

        if (!codes.contains("APPLE10")) {
            createVoucher("APPLE10", "Giảm 10% tối đa 2.000.000₫ cho đơn từ 5 triệu",
                    Voucher.TYPE_PERCENT, new BigDecimal("10"), new BigDecimal("2000000"),
                    new BigDecimal("5000000"), 200, "APPLE_BLUE", start, end, now);
        }
        if (!codes.contains("WELCOME500K")) {
            createVoucher("WELCOME500K", "Ưu đãi khách mới: Giảm 500.000₫ cho đơn từ 10 triệu",
                    Voucher.TYPE_FIXED, new BigDecimal("500000"), null,
                    new BigDecimal("10000000"), 100, "MIDNIGHT_GOLD", start, end, now);
        }
        if (!codes.contains("FREESHIP100")) {
            createVoucher("FREESHIP100", "Trợ giá 100.000₫ cho mọi đơn từ 1 triệu",
                    Voucher.TYPE_FIXED, new BigDecimal("100000"), null,
                    new BigDecimal("1000000"), 300, "EMERALD_TECH", start, end, now);
        }
        if (!codes.contains("NOEL2026")) {
            createVoucher("NOEL2026", "Giáng Sinh An Lành: Giảm ngay 800.000₫ cho đơn từ 15 triệu",
                    Voucher.TYPE_FIXED, new BigDecimal("800000"), null,
                    new BigDecimal("15000000"), 80, "CHRISTMAS_RED", start, end, now);
        }
    }

    private void createVoucher(String code, String name, String type, BigDecimal value, BigDecimal maxDiscount,
                               BigDecimal minOrder, int limit, String theme, LocalDate start, LocalDate end, Instant now) {
        Voucher v = new Voucher();
        v.setCode(code);
        v.setName(name);
        v.setDiscountType(type);
        v.setDiscountValue(value);
        v.setMaxDiscount(maxDiscount);
        v.setMinOrderAmount(minOrder);
        v.setUsageLimit(limit);
        v.setUsedCount(0);
        v.setBannerTheme(theme);
        v.setStartDate(start);
        v.setEndDate(end);
        v.setActiveFlag(1);
        v.setCreateDate(now);
        v.setUpdateDate(now);
        voucherDAO.save(v);
    }

    private void ensureSampleOrderAndWarranty(User demoCustomer, List<ProductInfo> products) {
        if (demoCustomer == null || products == null || products.isEmpty()) {
            return;
        }
        List<SalesOrder> existingOrders = salesOrderDAO.findAllIncludingInactive("", null, null);
        if (existingOrders == null || existingOrders.isEmpty()) {
            ProductInfo sampleProd = products.get(0);
            BigDecimal price = sampleProd.resolveSellPrice(new BigDecimal("31500000"));
            Instant orderTime = Instant.now().minus(12, ChronoUnit.DAYS);

            SalesOrder order = new SalesOrder();
            order.setOrderCode("DH-20261120-1001");
            order.setCustomer(demoCustomer);
            order.setReceiverName(demoCustomer.getName());
            order.setReceiverPhone("0909123456");
            order.setShippingAddress("Số 141 Chiến Thắng, Tân Triều, Thanh Trì, Hà Nội");
            order.setNote("Giao giờ hành chính, kiểm tra seal trước khi thanh toán.");
            order.setSubtotal(price);
            order.setDiscountAmount(new BigDecimal("500000"));
            order.setTotalAmount(price.subtract(new BigDecimal("500000")).max(BigDecimal.ZERO));
            order.setVoucherCode("WELCOME500K");
            order.setPaymentMethod(constant.PAY_VIETQR);
            order.setPaymentStatus(constant.PAY_PAID);
            order.setStatus(constant.ORDER_COMPLETED);
            order.setStockDeducted(Boolean.TRUE);
            order.setApprovedBy("admin");
            order.setApprovedAt(orderTime.plus(2, ChronoUnit.HOURS));
            order.setActiveFlag(1);
            order.setCreateDate(orderTime);
            order.setUpdateDate(orderTime.plus(2, ChronoUnit.DAYS));

            SalesOrderItem item = new SalesOrderItem();
            item.setProduct(sampleProd);
            item.setProductCode(sampleProd.getCode());
            item.setProductName(sampleProd.getName());
            item.setQty(1);
            item.setUnitPrice(price);
            item.setLineTotal(price);
            item.setWarrantyMonths(sampleProd.getEffectiveWarrantyMonths());
            item.setActiveFlag(1);
            item.setCreateDate(orderTime);
            item.setUpdateDate(orderTime);
            order.addItem(item);

            salesOrderDAO.save(order);
            log.info("Auto-seeded sample completed order DH-20261120-1001 for warranty demo");
        }

        List<ServiceTicket> existingTickets = serviceTicketDAO.findAllIncludingInactive("", null, null);
        if (existingTickets == null || existingTickets.isEmpty()) {
            Instant ticketTime = Instant.now().minus(2, ChronoUnit.DAYS);
            ServiceTicket ticket = new ServiceTicket();
            ticket.setTicketCode("BH-20261201-101");
            ticket.setUser(demoCustomer);
            ticket.setProduct(products.get(0));
            ticket.setOrderCode("DH-20261120-1001");
            ticket.setServiceType(ServiceTicket.TYPE_CONSULT);
            ticket.setCustomerName(demoCustomer.getName());
            ticket.setCustomerPhone("0909123456");
            ticket.setSerialNumber("DN8X4K92APPLE");
            ticket.setIssueDescription("Cần hướng dẫn kích hoạt gói bảo hành điện tử và cài đặt sao lưu iCloud miễn phí tại cửa hàng.");
            ticket.setAdminResponse("Bộ phận kỹ thuật đã tiếp nhận và kích hoạt bảo hành điện tử 12 tháng cho máy. Quý khách có thể ghé quầy dịch vụ bất kỳ khung giờ 8h30–20h00.");
            ticket.setHandledBy("admin");
            ticket.setStatus(constant.TICKET_RESOLVED);
            ticket.setActiveFlag(1);
            ticket.setCreateDate(ticketTime);
            ticket.setUpdateDate(ticketTime.plus(6, ChronoUnit.HOURS));
            serviceTicketDAO.save(ticket);
            log.info("Auto-seeded sample service ticket BH-20261201-101");
        }
    }

    private void ensureSampleReviews(User demoCustomer, List<ProductInfo> products) {
        if (demoCustomer == null || products == null || products.isEmpty()) return;
        List<ProductReview> existing = reviewDAO.findAllIncludingInactive("", null, null);
        if (existing != null && !existing.isEmpty()) return;

        String[] comments = {
                "Máy nguyên seal VN/A, đóng gói cực kỳ cẩn thận, giao nhanh trong ngày và check bảo hành chính hãng đầy đủ.",
                "Màn hình đẹp, pin trâu, nhân viên tư vấn nhiệt tình và hỗ trợ chuyển dữ liệu miễn phí.",
                "Giá bán hợp lý sau khi áp mã giảm giá, hóa đơn rõ ràng và thái độ phục vụ rất chuyên nghiệp."
        };
        Instant now = Instant.now();
        int limit = Math.min(3, products.size());
        for (int i = 0; i < limit; i++) {
            ProductReview r = new ProductReview();
            r.setProduct(products.get(i));
            r.setUser(demoCustomer);
            r.setRating(i == 2 ? 4 : 5);
            r.setComment(comments[i]);
            r.setVerifiedPurchase(i == 0);
            r.setActiveFlag(1);
            r.setCreateDate(now.minus(5 - i, ChronoUnit.DAYS));
            r.setUpdateDate(now.minus(5 - i, ChronoUnit.DAYS));
            reviewDAO.save(r);
        }
        log.info("Auto-seeded {} sample product reviews", limit);
    }

    private void ensureAdminEcommerceMenus() {
        List<Menu> allMenus = menuDAO.findAllIncludingInactive("", null, null);
        List<Role> allRoles = roleDAO.findAll("", null, null);
        if (allMenus == null || allRoles == null || allRoles.isEmpty()) return;

        Map<String, Menu> menuByUrl = new HashMap<>();
        Menu commerceFolder = null;
        int maxRootOrder = 0;
        for (Menu m : allMenus) {
            if (m.getUrl() != null && !"#".equals(m.getUrl().trim())) {
                menuByUrl.put(m.getUrl().trim(), m);
            }
            if (Integer.valueOf(0).equals(m.getParentId())) {
                if (m.getOrderIndex() != null && m.getOrderIndex() > maxRootOrder) {
                    maxRootOrder = m.getOrderIndex();
                }
                if (m.getName() != null && m.getName().trim().equalsIgnoreCase("Bán hàng & Dịch vụ")) {
                    commerceFolder = m;
                }
            }
        }

        Set<Role> adminManagerRoles = new LinkedHashSet<>();
        Set<Role> operationalRoles = new LinkedHashSet<>();
        for (Role r : allRoles) {
            String rn = r.getRoleName() != null ? r.getRoleName().toUpperCase(Locale.ROOT) : "";
            if (constant.ROLE_CUSTOMER.equals(rn)) continue;
            if (rn.contains("ADMIN") || rn.contains("MANAGER")) {
                adminManagerRoles.add(r);
                operationalRoles.add(r);
            } else if (rn.contains("STAFF")) {
                operationalRoles.add(r);
            }
        }
        if (adminManagerRoles.isEmpty()) return;

        Instant now = Instant.now();
        if (commerceFolder == null) {
            commerceFolder = new Menu();
            commerceFolder.setParentId(0);
            commerceFolder.setUrl("#");
            commerceFolder.setName("Bán hàng & Dịch vụ");
            commerceFolder.setOrderIndex(maxRootOrder + 1);
            commerceFolder.setActiveFlag(1);
            commerceFolder.setCreateDate(now);
            commerceFolder.setUpdateDate(now);
            menuDAO.save(commerceFolder);
            grantAuth(commerceFolder, operationalRoles, now);
            log.info("Auto-registered sidebar folder: Bán hàng & Dịch vụ");
        }

        int folderId = commerceFolder.getId();
        // Visible sidebar items
        Menu orderMenu = ensureMenu("/order/list", "Đơn hàng bán lẻ", folderId, 1, menuByUrl, operationalRoles, now);
        Menu voucherMenu = ensureMenu("/voucher/list", "Mã giảm giá (Voucher)", folderId, 2, menuByUrl, adminManagerRoles, now);
        Menu ticketMenu = ensureMenu("/service-ticket/list", "Bảo hành & Dịch vụ", folderId, 3, menuByUrl, operationalRoles, now);

        // Hidden CRUD action URLs (orderIndex = -1)
        ensureMenu("/order/view", "Xem chi tiết đơn hàng", orderMenu.getId(), -1, menuByUrl, operationalRoles, now);
        ensureMenu("/order/approve", "Duyệt & xuất kho đơn hàng", orderMenu.getId(), -1, menuByUrl, operationalRoles, now);
        ensureMenu("/order/shipping", "Chuyển giao hàng", orderMenu.getId(), -1, menuByUrl, operationalRoles, now);
        ensureMenu("/order/complete", "Hoàn thành đơn hàng", orderMenu.getId(), -1, menuByUrl, operationalRoles, now);
        ensureMenu("/order/confirm-payment", "Xác nhận thanh toán QR", orderMenu.getId(), -1, menuByUrl, adminManagerRoles, now);
        ensureMenu("/order/cancel", "Hủy đơn hàng", orderMenu.getId(), -1, menuByUrl, adminManagerRoles, now);

        ensureMenu("/voucher/add", "Thêm mã giảm giá", voucherMenu.getId(), -1, menuByUrl, adminManagerRoles, now);
        ensureMenu("/voucher/edit", "Sửa mã giảm giá", voucherMenu.getId(), -1, menuByUrl, adminManagerRoles, now);
        ensureMenu("/voucher/view", "Xem mã giảm giá", voucherMenu.getId(), -1, menuByUrl, adminManagerRoles, now);
        ensureMenu("/voucher/save", "Lưu mã giảm giá", voucherMenu.getId(), -1, menuByUrl, adminManagerRoles, now);
        ensureMenu("/voucher/delete", "Xóa mã giảm giá", voucherMenu.getId(), -1, menuByUrl, adminManagerRoles, now);
        ensureMenu("/voucher/toggle", "Bật/tắt mã giảm giá", voucherMenu.getId(), -1, menuByUrl, adminManagerRoles, now);

        ensureMenu("/service-ticket/view", "Xem phiếu bảo hành", ticketMenu.getId(), -1, menuByUrl, operationalRoles, now);
        ensureMenu("/service-ticket/update", "Cập nhật xử lý bảo hành", ticketMenu.getId(), -1, menuByUrl, operationalRoles, now);
    }

    private Menu ensureMenu(String url, String name, int parentId, int orderIndex,
                            Map<String, Menu> menuByUrl, Set<Role> rolesToGrant, Instant now) {
        Menu menu = menuByUrl.get(url);
        if (menu == null) {
            menu = new Menu();
            menu.setUrl(url);
            menu.setName(name);
            menu.setParentId(parentId);
            menu.setOrderIndex(orderIndex);
            menu.setActiveFlag(1);
            menu.setCreateDate(now);
            menu.setUpdateDate(now);
            menuDAO.save(menu);
            menuByUrl.put(url, menu);
            grantAuth(menu, rolesToGrant, now);
        }
        return menu;
    }

    private void grantAuth(Menu menu, Set<Role> roles, Instant now) {
        for (Role role : roles) {
            List<Auth> existing = authDAO.findByRoleAndMenu(role.getId(), menu.getId());
            if (existing == null || existing.isEmpty()) {
                Auth a = new Auth();
                a.setRole(role);
                a.setMenu(menu);
                a.setPermission(1);
                a.setActiveFlag(1);
                a.setCreateDate(now);
                a.setUpdateDate(now);
                authDAO.save(a);
            }
        }
    }
}
