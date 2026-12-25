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
                "/assets/img/products/iphone-16-pro-max-2.jpg\n/assets/img/products/iphone-16-pro-max-3.jpg\n/assets/img/products/iphone-16-pro-max-4.jpg\n/assets/img/products/iphone-16-pro-max-5.jpg\n/assets/img/catalog/iphone-16-pro-max-detail-1.jpg\n/assets/img/catalog/iphone-16-pro-max-detail-5.jpg",
                10, "32990000", "29500000", 18, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP16P-128-NT", "iPhone 16 Pro 128GB Titan Tự Nhiên",
                "/assets/img/products/iphone-16-pro-1.jpg",
                "/assets/img/catalog/iphone-16-pro-detail-1.webp\n/assets/img/catalog/iphone-16-pro-detail-3.webp",
                10, "26990000", "24200000", 6, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP16-128-UL", "iPhone 16 128GB Xanh Lưu Ly",
                "/assets/img/products/iphone-16-blue-1.jpg",
                "/assets/img/products/iphone-16-blue-2.jpg\n/assets/img/products/iphone-16-blue-3.jpg\n/assets/img/products/iphone-16-blue-4.jpg\n/assets/img/catalog/iphone-16-detail-7.jpg\n/assets/img/catalog/iphone-16-detail-10.jpg",
                10, "21490000", "19200000", 22, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP15PM-256-BT", "iPhone 15 Pro Max 256GB Titan Xanh",
                "/assets/img/products/iphone-15-pro-max-1.jpg",
                "/assets/img/catalog/iphone-15-pro-max-detail-1.jpg\n/assets/img/catalog/iphone-15-pro-max-detail-8.jpg\n/assets/img/catalog/iphone-15-pro-max-detail-3.jpg",
                8, "27990000", "25200000", 9, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP15-128-PK", "iPhone 15 128GB Hồng Pastel",
                "/assets/img/products/iphone-15-pink-1.jpg",
                "/assets/img/products/iphone-15-pink-2.jpg\n/assets/img/catalog/iphone-15-detail-2.webp\n/assets/img/catalog/iphone-15-detail-6.jpg",
                8, "18990000", "16900000", 14, 12));
        list.add(new SeedSku("CAT-IPAD", "IPAD-PRO-M4", "iPad Pro M4 11 inch Wi-Fi 256GB Đen Không Gian",
                "/assets/img/products/ipad-pro-m4-1.jpg",
                "/assets/img/products/ipad-pro-m4-2.jpg\n/assets/img/products/ipad-pro-m4-3.jpg\n/assets/img/products/ipad-pro-m4-4.jpg\n/assets/img/catalog/ipad-pro-11-detail-0.webp\n/assets/img/catalog/ipad-pro-11-detail-2.webp",
                6, "28490000", "25600000", 7, 12));
        list.add(new SeedSku("CAT-IPAD", "IPAD-AIR-M2", "iPad Air M2 11 inch Wi-Fi 128GB Ánh Sao",
                "/assets/img/products/ipad-air-m2-1.jpg",
                "/assets/img/products/ipad-air-m2-2.jpg\n/assets/img/products/ipad-air-m2-3.jpg\n/assets/img/products/ipad-air-m2-4.jpg\n/assets/img/catalog/ipad-air-11-detail-0.webp\n/assets/img/catalog/ipad-air-11-detail-2.webp",
                6, "16490000", "14800000", 12, 12));
        list.add(new SeedSku("CAT-MACBOOK", "MBA-M3-13", "MacBook Air M3 13 inch 16GB/256GB Đêm Xanh Thẳm",
                "/assets/img/products/macbook-air-m3-1.jpg",
                "/assets/img/products/macbook-air-m3-2.jpg\n/assets/img/products/macbook-air-m3-3.jpg\n/assets/img/products/macbook-air-m3-4.jpg\n/assets/img/catalog/macbook-air-13-detail-2.webp\n/assets/img/catalog/macbook-air-13-detail-3.webp",
                5, "27990000", "25200000", 9, 12));
        list.add(new SeedSku("CAT-ACC", "CHG-20W-USBC", "Củ sạc nhanh Apple USB-C 20W Chính Hãng",
                "/assets/img/products/apple-charger-20w-1.jpg",
                "/assets/img/products/apple-charger-20w-2.jpg\n/assets/img/products/apple-charger-20w-3.jpg\n/assets/img/products/apple-charger-20w-4.jpg\n/assets/img/catalog/charger-detail-0.jpg\n/assets/img/catalog/charger-detail-1.webp",
                20, "490000", "360000", 35, 6));
        list.add(new SeedSku("CAT-ACC", "CASE-MS-16PM", "Ốp lưng Silicone MagSafe Chính Hãng Apple",
                "/assets/img/products/magsafe-case-16pm-1.jpg",
                "/assets/img/products/magsafe-case-16pm-2.jpg\n/assets/img/products/magsafe-case-16pm-3.jpg\n/assets/img/products/magsafe-case-16pm-4.jpg\n/assets/img/catalog/silicone-detail-0.webp\n/assets/img/catalog/silicone-detail-1.webp",
                15, "1290000", "980000", 18, 6));

        // 11..25: Dải sản phẩm đầy đủ từ iPhone 8 Like New -> iPhone 18 Pro Max + iPad + MacBook + Combo (Tổng 25 SKU)
        list.add(new SeedSku("CAT-IPHONE", "IP08-64-GD", "iPhone 8 64GB Vàng Gold (Like New 99%)",
                "/assets/img/products/iphone-8-1.jpg",
                "/assets/img/products/iphone-8-2.jpg\n/assets/img/products/iphone-8-3.jpg\n/assets/img/products/iphone-8-4.jpg\n/assets/img/catalog/iphone-8-detail-0.webp",
                6, "4290000", "3500000", 14, 6));
        list.add(new SeedSku("CAT-IPHONE", "IP11-128-PR", "iPhone 11 128GB Tím Pastel VN/A",
                "/assets/img/catalog/iphone-11-color-3.png",
                "/assets/img/products/iphone-11-2.jpg\n/assets/img/products/iphone-11-3.jpg\n/assets/img/catalog/iphone-11-view-6.jpg",
                8, "8490000", "7300000", 16, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP12-128-BL", "iPhone 12 128GB Xanh Dương VN/A",
                "/assets/img/products/iphone-12-1.jpg",
                "/assets/img/products/iphone-12-2.jpg\n/assets/img/catalog/iphone-12-detail-11.webp\n/assets/img/products/iphone-12-3.jpg\n/assets/img/catalog/iphone-12-detail-1.jpg",
                8, "10990000", "9500000", 15, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP13-128-MN", "iPhone 13 128GB Đêm Xanh Thẳm VN/A",
                "/assets/img/products/iphone-13-1.jpg",
                "/assets/img/products/iphone-13-2.jpg\n/assets/img/products/iphone-13-3.jpg\n/assets/img/products/iphone-13-4.jpg\n/assets/img/catalog/iphone-13-detail-1.webp\n/assets/img/catalog/iphone-13-detail-2.webp",
                8, "13490000", "11800000", 19, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP14-128-SL", "iPhone 14 128GB Ánh Sao VN/A",
                "/assets/img/products/iphone-14-1.jpg",
                "/assets/img/catalog/iphone-14-color-0.jpg\n/assets/img/catalog/iphone-14-color-1.jpg\n/assets/img/catalog/iphone-14-color-3.jpg\n/assets/img/catalog/iphone-14-detail-12.jpg\n/assets/img/catalog/iphone-14-detail-1.jpg",
                8, "15990000", "14100000", 13, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP16PM-512-DT", "iPhone 16 Pro Max 512GB Titan Sa Mạc",
                "/assets/img/products/iphone-16-pro-max-1.jpg",
                "/assets/img/products/iphone-16-pro-max-2.jpg\n/assets/img/products/iphone-16-pro-max-3.jpg\n/assets/img/products/iphone-16-pro-max-4.jpg\n/assets/img/products/iphone-16-pro-max-5.jpg\n/assets/img/catalog/iphone-16-pro-max-detail-1.jpg\n/assets/img/catalog/iphone-16-pro-max-detail-5.jpg",
                6, "37990000", "34200000", 7, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP17-AIR-256", "iPhone 17 Air 256GB Titan Xanh Băng VN/A",
                "/assets/img/products/iphone-17-air-1.jpg",
                "/assets/img/products/iphone-17-air-2.jpg\n/assets/img/products/iphone-17-air-3.jpg\n/assets/img/products/iphone-17-air-4.jpg\n/assets/img/catalog/iphone-air-detail-1.jpg\n/assets/img/catalog/iphone-air-detail-5.jpg",
                8, "25990000", "23200000", 11, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP17P-256-TS", "iPhone 17 Pro 256GB Titan Bạc VN/A",
                "/assets/img/catalog/iphone-17-pro-color-0.jpg",
                "/assets/img/catalog/iphone-17-pro-color-1.jpg\n/assets/img/catalog/iphone-17-pro-color-2.jpg\n/assets/img/catalog/iphone-17-pro-detail-5.webp\n/assets/img/catalog/iphone-17-pro-detail-2.jpg",
                8, "31490000", "28200000", 10, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP17PM-256-TS", "iPhone 17 Pro Max 256GB Titan Bạc VN/A",
                "/assets/img/products/iphone-17-pro-max-1.jpg",
                "/assets/img/products/iphone-17-pro-max-2.jpg\n/assets/img/products/iphone-17-pro-max-3.jpg\n/assets/img/products/iphone-17-pro-max-4.jpg\n/assets/img/products/iphone-17-pro-max-5.jpg\n/assets/img/catalog/iphone-17-pro-max-detail-2.webp\n/assets/img/catalog/iphone-17-pro-max-detail-6.webp",
                6, "35990000", "32400000", 8, 12));
        list.add(new SeedSku("CAT-IPHONE", "IP18PM-512-CB", "iPhone 18 Pro Max 512GB Titan Đen Vũ Trụ VN/A",
                "/assets/img/products/iphone-18-pro-max-1.jpg",
                "/assets/img/products/iphone-18-pro-max-2.jpg\n/assets/img/products/iphone-18-pro-max-3.jpg\n/assets/img/products/iphone-18-pro-max-4.jpg\n/assets/img/products/iphone-18-pro-max-5.jpg",
                5, "42990000", "38600000", 6, 12));
        list.add(new SeedSku("CAT-IPHONE", "IPDUO-512-SW", "iPhone Duo Fold 512GB Star White VN/A",
                "/assets/img/products/iphone-duo-1.jpg",
                "/assets/img/products/iphone-duo-2.jpg\n/assets/img/products/iphone-duo-3.jpg\n/assets/img/products/iphone-duo-4.jpg",
                4, "46990000", "42200000", 6, 12));
        list.add(new SeedSku("CAT-IPAD", "IPAD-PRO-M4-13", "iPad Pro M4 13 inch Wi-Fi 512GB Bạc Silver",
                "/assets/img/products/ipad-pro-m4-13-1.jpg",
                "/assets/img/products/ipad-pro-m4-13-2.jpg\n/assets/img/catalog/ipad-pro-13-view-1.png\n/assets/img/catalog/ipad-pro-13-view-2.png",
                5, "39990000", "35800000", 5, 12));
        list.add(new SeedSku("CAT-IPAD", "IPAD-AIR-M2-13", "iPad Air M2 13 inch Wi-Fi 256GB Ánh Sao",
                "/assets/img/catalog/ipad-air-13-color-2.png",
                "/assets/img/catalog/ipad-air-13-view-3.jpg\n/assets/img/catalog/ipad-air-13-view-5.jpg\n/assets/img/catalog/ipad-air-13-color-0.png\n/assets/img/catalog/ipad-air-13-color-1.png",
                6, "22990000", "20400000", 8, 12));
        list.add(new SeedSku("CAT-MACBOOK", "MBA-M3-15", "MacBook Air M3 15 inch 16GB/512GB Ánh Sao",
                "/assets/img/products/macbook-air-m3-15-1.jpg",
                "/assets/img/products/macbook-air-m3-15-2.jpg\n/assets/img/products/macbook-air-m3-15-3.jpg\n/assets/img/products/macbook-air-m3-15-4.jpg\n/assets/img/catalog/macbook-air-15-detail-2.webp\n/assets/img/catalog/macbook-air-15-detail-3.webp",
                4, "34990000", "31400000", 6, 12));
        list.add(new SeedSku("CAT-MACBOOK", "MBP-M4-14", "MacBook Pro M4 14 inch 16GB/512GB Đen Không Gian",
                "/assets/img/products/macbook-pro-m4-1.jpg",
                "/assets/img/products/macbook-pro-m4-2.jpg\n/assets/img/products/macbook-pro-m4-3.jpg\n/assets/img/products/macbook-pro-m4-4.jpg\n/assets/img/catalog/macbook-pro-14-detail-1.jpg\n/assets/img/catalog/macbook-pro-14-detail-0.jpg",
                4, "42990000", "38800000", 5, 12));
        list.add(new SeedSku("CAT-ACC", "COMBO-CHG-CASE", "Combo Sạc nhanh Apple 20W + Ốp MagSafe Chính Hãng",
                "/assets/img/products/combo-charger-case-1.jpg",
                "/assets/img/products/combo-charger-case-2.jpg\n/assets/img/products/combo-charger-case-3.jpg\n/assets/img/catalog/charger-detail-1.webp\n/assets/img/catalog/silicone-detail-0.webp",
                10, "1650000", "1280000", 20, 6));
        return list;
    }

    private boolean isBundledPhoto(String path) {
        return path == null || path.isBlank() || path.startsWith("/assets/img/products/") || path.startsWith("/assets/img/catalog/");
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
                    if (isBundledPhoto(p.getImgUrl()) && !spec.imgUrl.equals(p.getImgUrl())) {
                        p.setImgUrl(spec.imgUrl);
                        dirty = true;
                    }
                    if (p.getGalleryImageList().stream().allMatch(this::isBundledPhoto) && !spec.galleryUrls.equals(p.getGalleryUrls())) {
                        p.setGalleryUrls(spec.galleryUrls);
                        dirty = true;
                    }
                    // Đồng bộ phân loại Like New & bảo hành 6 tháng cho iPhone 8 cũ tuyển chọn
                    if ("IP08-64-GD".equals(codeKey)) {
                        if (!spec.name.equals(p.getName())) {
                            p.setName(spec.name);
                            dirty = true;
                        }
                        if (!Integer.valueOf(spec.warrantyMonths).equals(p.getWarrantyMonths())) {
                            p.setWarrantyMonths(spec.warrantyMonths);
                            dirty = true;
                        }
                    }
                } else {
                    // Sửa đường dẫn ảnh cũ cho các mã mở rộng cũ (IP16P-256-NT, IP16-256-UL, MBA-M3-13-512) nếu tồn tại
                    String repairedImg = repairLegacyImageUrl(p.getImgUrl());
                    if (repairedImg != null && !repairedImg.equals(p.getImgUrl())) {
                        p.setImgUrl(repairedImg);
                        dirty = true;
                    }
                    String repairedGallery = resolveDefaultGalleryUrls(p.getImgUrl());
                    if (repairedGallery != null && p.getGalleryImageList().stream().allMatch(this::isBundledPhoto) && (p.getGalleryUrls() == null || !p.getGalleryUrls().contains("-4.jpg"))) {
                        p.setGalleryUrls(repairedGallery);
                        dirty = true;
                    }
                }

                String rich = detailedSpecs.get(codeKey);
                if (rich != null && (p.getDescription() == null
                        || !p.getDescription().contains("Đối tượng phù hợp:")
                        || !rich.equals(p.getDescription()))) {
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
                "Flagship cao cấp của Apple với khung viền Titan Cấp 5 siêu bền, sắc Titan Sa Mạc sang trọng, chip A18 Pro 3nm và thời lượng pin dài ấn tượng.\n"
                + "Sở hữu màn hình 6.9 inch viền mỏng kỷ lục mang lại không gian hiển thị rộng rãi cho giải trí và chỉnh sửa hình ảnh, kết hợp nút Camera Control cảm ứng lực giúp lấy nét, thu phóng và quay 4K 120fps Dolby Vision chỉ bằng một thao tác trượt nhẹ.\n"
                + "- Thiết kế & Chất liệu: Khung Titan Cấp 5 hoàn thiện phun cát mịn, mặt lưng kính nhám, kính trước Ceramic Shield thế hệ mới\n"
                + "- Màn hình: 6.9 inch Super Retina XDR OLED (2868 × 1320), ProMotion 1–120Hz, Always-On Display, độ sáng đỉnh 2000 nit\n"
                + "- Chip xử lý & AI: Apple A18 Pro 3nm (6 nhân CPU, 6 nhân GPU, 16 nhân Neural Engine), tối ưu toàn diện Apple Intelligence\n"
                + "- RAM & Bộ nhớ: RAM 8GB đa nhiệm mượt mà · Bộ nhớ trong 256GB NVMe tốc độ cao\n"
                + "- Camera sau: 48MP Fusion (f/1.78) + 48MP Ultra Wide chụp Macro + 12MP Telephoto 5x Tetraprism, quay 4K 120fps ProRes\n"
                + "- Camera trước: 12MP TrueDepth (f/1.9) lấy nét tự động, quay 4K Dolby Vision, bảo mật Face ID\n"
                + "- Pin & Sạc: Xem video đến 33 giờ, sạc nhanh USB-C 20W+ (50% trong 30 phút), MagSafe 25W & Qi2\n"
                + "- Kết nối & Tính năng: USB-C chuẩn USB 3 (10Gb/s), Wi-Fi 7, 5G, Dual SIM (1 Nano SIM + eSIM), nút Action & Camera Control\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68 (sâu 6m trong 30 phút), trọng lượng 227g · Chính hãng VN/A bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Người dùng yêu thích màn hình lớn, pin bền cả ngày, thường xuyên chụp ảnh chuyên nghiệp và muốn một chiếc iPhone đầu bảng dùng ổn định 4–5 năm.\n"
                + "Trong hộp gồm: iPhone 16 Pro Max 256GB nguyên seal VN/A, cáp sạc USB-C bện dù 1m, que lấy SIM và tài liệu hướng dẫn. Miễn phí cài đặt & chuyển dữ liệu iCloud 1-1 tại showroom.");

        map.put("IP16PM-512-DT",
                "Phiên bản dung lượng lớn 512GB của iPhone 16 Pro Max Titan Sa Mạc, tối ưu cho nhà sáng tạo nội dung quay video ProRes 4K 120fps và lưu trữ thư viện ảnh RAW khổng lồ.\n"
                + "Kết hợp sức mạnh đồ họa hỗ trợ Ray Tracing phần cứng từ chip A18 Pro với 4 micro chuẩn phòng thu có tính năng Hòa Âm (Audio Mix), cho phép bạn quay dựng vlog, phim ngắn và làm việc di động ngay trên điện thoại không lo đầy bộ nhớ.\n"
                + "- Thiết kế & Chất liệu: Khung Titan Cấp 5 màu Titan Sa Mạc, viền màn hình siêu mỏng, mặt kính Ceramic Shield bền gấp 2 lần\n"
                + "- Màn hình: 6.9 inch Super Retina XDR OLED, ProMotion 120Hz thích ứng, hỗ trợ HDR10 & Dolby Vision\n"
                + "- Chip xử lý & AI: Apple A18 Pro 3nm thế hệ 2, tăng tốc Ray Tracing phần cứng và xử lý tác vụ AI trực tiếp trên máy\n"
                + "- RAM & Bộ nhớ: RAM 8GB · Bộ nhớ 512GB cực rộng lưu trữ hàng chục nghìn ảnh ProRAW 48MP & video 4K\n"
                + "- Camera sau: Bộ 3 camera Pro 48MP + 48MP + Telephoto 5x 120mm, chụp ảnh chân dung thế hệ mới, 4 micro chuẩn studio\n"
                + "- Camera trước: 12MP TrueDepth hỗ trợ Chế độ Điện ảnh 4K và chụp đêm sắc nét\n"
                + "- Pin & Sạc: Pin đến 33 giờ phát video, hỗ trợ sạc nhanh USB-C & sạc không dây MagSafe 25W\n"
                + "- Kết nối & Tính năng: USB-C 10Gb/s xuất thẳng video ProRes ra ổ cứng SSD rời, Wi-Fi 7, 5G tốc độ cao\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68, trọng lượng 227g · Chính hãng VN/A nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Nhà sáng tạo nội dung, TikToker/YouTuber, nhiếp ảnh gia di động và doanh nhân cần không gian lưu trữ 512GB thoải mái không phụ thuộc dung lượng mây.\n"
                + "Trong hộp gồm: iPhone 16 Pro Max 512GB nguyên seal, cáp USB-C bện dù 1m chính hãng Apple và đầy đủ giấy tờ hướng dẫn.");

        map.put("IP16P-128-NT",
                "Trọn vẹn sức mạnh dòng Pro với cụm camera Telephoto 5x và chip A18 Pro trong thiết kế 6.3 inch Titan Tự Nhiên gọn gàng, dễ cầm nắm bằng một tay.\n"
                + "Lần đầu tiên bản Pro tiêu chuẩn được trang bị ống kính tiềm vọng Tetraprism zoom quang 5x ngang ngửa Pro Max, đồng thời giữ trọng lượng nhẹ chỉ 199g giúp thao tác liên tục cả ngày không mỏi tay.\n"
                + "- Thiết kế & Chất liệu: Khung Titan Tự Nhiên (Natural Titanium) tinh tế, mặt lưng kính nhám chống bám vân tay\n"
                + "- Màn hình: 6.3 inch Super Retina XDR OLED (2622 × 1206), ProMotion 120Hz, Always-On Display, độ sáng 2000 nit\n"
                + "- Chip xử lý & AI: Apple A18 Pro 3nm (6 nhân CPU, 6 nhân GPU), hỗ trợ đầy đủ Apple Intelligence\n"
                + "- RAM & Bộ nhớ: RAM 8GB · Bộ nhớ trong 128GB chuẩn tốc độ cao\n"
                + "- Camera sau: 48MP Fusion + 48MP Ultra Wide Macro + 12MP Telephoto 5x quang học, nút Camera Control cảm ứng\n"
                + "- Camera trước: 12MP TrueDepth tự động lấy nét, Face ID bảo mật cao\n"
                + "- Pin & Sạc: Xem video lên đến 27 giờ, sạc nhanh USB-C (50% trong 30 phút), MagSafe 25W\n"
                + "- Kết nối & Tính năng: USB-C 10Gb/s, Wi-Fi 7, 5G, nút Action tùy biến nhanh, 1 Nano SIM + eSIM\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68, trọng lượng 199g · Chính hãng VN/A bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Người dùng yêu thích máy cao cấp gọn tay nhưng vẫn muốn đầy đủ màn hình 120Hz, khung Titan sang trọng và camera zoom quang 5x chuẩn Pro.\n"
                + "Trong hộp gồm: iPhone 16 Pro 128GB Titan Tự Nhiên nguyên seal, cáp sạc USB-C bện dù 1m và sách hướng dẫn sử dụng.");

        map.put("IP16P-256-NT",
                "Lựa chọn cân bằng hoàn hảo nhất dòng iPhone 16 Pro: thân máy 6.3 inch gọn nhẹ Titan Tự Nhiên, camera Tele 5x và dung lượng 256GB thoải mái lưu trữ.\n"
                + "Mang lại tốc độ xử lý vượt trội cho công việc, chơi game đồ họa cao và quay video 4K 120fps với bộ nhớ 256GB đủ dùng dài hạn mà không phải xóa ảnh thường xuyên.\n"
                + "- Thiết kế & Chất liệu: Khung Titan Cấp 5 hoàn thiện tự nhiên, kính Ceramic Shield siêu bền\n"
                + "- Màn hình: 6.3 inch Super Retina XDR OLED 120Hz ProMotion, Dynamic Island trực quan\n"
                + "- Chip xử lý & AI: Apple A18 Pro 3nm hiệu năng đầu bảng, tiết kiệm năng lượng vượt trội\n"
                + "- RAM & Bộ nhớ: RAM 8GB · Bộ nhớ trong 256GB tối ưu cho ảnh 48MP và ứng dụng nặng\n"
                + "- Camera sau: 48MP Fusion + 48MP Ultra Wide + Telephoto 5x, Phong cách Nhiếp ảnh thế hệ mới\n"
                + "- Camera trước: 12MP TrueDepth hỗ trợ Face ID và quay video HDR Dolby Vision\n"
                + "- Pin & Sạc: Pin xem video đến 27 giờ, USB-C 10Gb/s, sạc không dây MagSafe 25W & Qi2\n"
                + "- Kết nối & Tính năng: Wi-Fi 7, 5G, nút Camera Control chuyên dụng, hỗ trợ chuẩn xuất SSD ngoài\n"
                + "- Kháng nước & Bảo hành: IP68, nặng 199g · Hàng VN/A chính hãng bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Khách hàng cần sự gọn nhẹ của bản Pro kết hợp mức dung lượng 256GB an tâm cho nhu cầu chụp ảnh, quay phim và làm việc nhiều năm.\n"
                + "Trong hộp gồm: Máy iPhone 16 Pro 256GB nguyên seal và cáp USB-C bện dù 1m chính hãng Apple.");

        map.put("IP16-128-UL",
                "Mặt lưng kính pha màu Xanh Lưu Ly (Ultramarine) trẻ trung nổi bật, nâng cấp vượt bậc lên chip Apple A18 3nm, nút Action và nút Camera Control tiện lợi.\n"
                + "Cụm camera kép đặt dọc hoàn toàn mới cho phép quay Video Không Gian (Spatial Video) sống động và chụp cận cảnh Macro sắc nét trong thân máy nhôm siêu nhẹ chỉ 170g.\n"
                + "- Thiết kế & Chất liệu: Khung nhôm chuẩn hàng không vũ trụ bo cong mềm mại, mặt lưng kính pha màu Xanh Lưu Ly\n"
                + "- Màn hình: 6.1 inch Super Retina XDR OLED (2556 × 1179), độ sáng đỉnh 2000 nit ngoài trời, Dynamic Island\n"
                + "- Chip xử lý & AI: Apple A18 3nm (CPU nhanh hơn 30% so với iPhone 15), hỗ trợ trọn bộ Apple Intelligence\n"
                + "- RAM & Bộ nhớ: RAM 8GB chạy mượt iOS lâu dài · Bộ nhớ trong 128GB\n"
                + "- Camera sau: 48MP Fusion (tích hợp Tele 2x quang học) + 12MP Ultra Wide hỗ trợ chụp Macro & Spatial Video\n"
                + "- Camera trước: 12MP TrueDepth sắc nét, lấy nét tự động, mở khóa Face ID nhanh nhạy\n"
                + "- Pin & Sạc: Thời lượng xem video lên đến 22 giờ, cổng USB-C tiện dụng, sạc không dây MagSafe 25W\n"
                + "- Kết nối & Tính năng: Wi-Fi 7, 5G, nút Tác vụ (Action Button), nút điều khiển Camera Control\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68, trọng lượng siêu nhẹ 170g · Chính hãng VN/A bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Sinh viên, nhân viên văn phòng và người dùng thích màu sắc cá tính, gọn nhẹ, chụp ảnh đẹp và cần hiệu năng chip A18 mới nhất trong tầm giá 20 triệu.\n"
                + "Trong hộp gồm: iPhone 16 128GB Xanh Lưu Ly nguyên seal, cáp sạc USB-C bện dù 1m chính hãng và tài liệu hướng dẫn.");

        map.put("IP16-256-UL",
                "Phiên bản iPhone 16 dung lượng 256GB màu Xanh Lưu Ly lý tưởng cho người thích chụp ảnh du lịch, quay vlog hàng ngày trong thân máy nhẹ chỉ 170g.\n"
                + "Tận hưởng trọn vẹn hiệu năng chip Apple A18 3nm, RAM 8GB mượt mà cùng không gian lưu trữ gấp đôi 256GB giúp lưu giữ trọn vẹn kỷ niệm mà không cần nâng cấp dung lượng iCloud.\n"
                + "- Thiết kế & Chất liệu: Khung nhôm hàng không, mặt kính pha màu Xanh Lưu Ly chống bám vân tay tốt\n"
                + "- Màn hình: 6.1 inch Super Retina XDR OLED sắc nét, phủ kính Ceramic Shield thế hệ mới\n"
                + "- Chip xử lý & AI: Apple A18 3nm (5 nhân GPU), hỗ trợ Apple Intelligence và game đồ họa cao\n"
                + "- RAM & Bộ nhớ: RAM 8GB · Bộ nhớ 256GB rộng rãi cho ảnh 48MP và ứng dụng\n"
                + "- Camera sau: 48MP Fusion (zoom 2x quang học) + 12MP Ultra Wide chụp Macro, nút Camera Control\n"
                + "- Camera trước: 12MP TrueDepth hỗ trợ chụp chân dung xóa phông tự nhiên\n"
                + "- Pin & Sạc: Xem video đến 22 giờ, cổng USB-C, sạc nhanh 20W+ và MagSafe 25W\n"
                + "- Kết nối & Tính năng: Wi-Fi 7, 5G, Dual SIM (Nano SIM + eSIM), nút Action Button\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68, trọng lượng 170g · Hàng VN/A bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Người dùng yêu thích thiết kế gọn nhẹ của iPhone 16 nhưng có nhu cầu lưu trữ nhiều ảnh, video du lịch và ứng dụng dài hạn.\n"
                + "Trong hộp gồm: iPhone 16 256GB nguyên seal, cáp sạc USB-C bện dù 1m chính hãng Apple.");

        map.put("IP15PM-256-BT",
                "Mẫu flagship khung Titan Xanh biểu tượng với trọng lượng nhẹ vượt trội, chip A17 Pro 3nm mạnh mẽ và camera zoom quang 5x ở mức giá cực kỳ tối ưu.\n"
                + "Sở hữu màn hình 6.7 inch ProMotion 120Hz sắc nét cùng cổng USB-C chuẩn USB 3 tốc độ cao và nút Action Button, mang lại trải nghiệm cao cấp chuẩn Pro với chi phí tiết kiệm hơn rõ rệt.\n"
                + "- Thiết kế & Chất liệu: Khung Titan Cấp 5 màu Titan Xanh (Blue Titanium) nhẹ chỉ 221g, viền bo mềm êm tay\n"
                + "- Màn hình: 6.7 inch Super Retina XDR OLED, ProMotion 120Hz, Always-On Display, Dynamic Island\n"
                + "- Chip xử lý & AI: Apple A17 Pro 3nm (6 nhân CPU, 6 nhân GPU hỗ trợ Ray Tracing), hỗ trợ Apple Intelligence\n"
                + "- RAM & Bộ nhớ: RAM 8GB · Bộ nhớ trong 256GB tiêu chuẩn cao cấp\n"
                + "- Camera sau: 48MP chính + 12MP Ultra Wide + 12MP Telephoto 5x (tiêu cự 120mm) chụp chân dung & xa cực nét\n"
                + "- Camera trước: 12MP TrueDepth lấy nét tự động, Face ID bảo mật cao\n"
                + "- Pin & Sạc: Thời lượng xem video lên đến 29 giờ, sạc nhanh USB-C và sạc không dây MagSafe 15W\n"
                + "- Kết nối & Tính năng: USB-C chuẩn USB 3 (10Gb/s), Wi-Fi 6E, 5G, nút Action tùy biến\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68, trọng lượng 221g · Chính hãng VN/A bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Người dùng muốn sở hữu trải nghiệm màn hình lớn 120Hz, khung Titan và camera zoom 5x đẳng cấp với mức ngân sách tiết kiệm hơn đời mới nhất.\n"
                + "Trong hộp gồm: iPhone 15 Pro Max 256GB Titan Xanh nguyên seal, cáp sạc USB-C bện dù 1m và hướng dẫn sử dụng.");

        map.put("IP15-128-PK",
                "Chiếc iPhone màu Hồng Pastel nhẹ nhàng được yêu thích nhất phân khúc dưới 20 triệu với mặt lưng kính nhám mịn, Dynamic Island và camera chính 48MP.\n"
                + "Chuyển sang cổng sạc USB-C đồng bộ tiện lợi với iPad và MacBook, kết hợp camera 48MP hỗ trợ zoom quang 2x giúp ảnh chụp chân dung, du lịch sắc nét rõ rệt trong mọi điều kiện ánh sáng.\n"
                + "- Thiết kế & Chất liệu: Khung nhôm hàng không cạnh bo tròn, mặt lưng kính pha màu nhám Hồng Pastel tinh tế\n"
                + "- Màn hình: 6.1 inch Super Retina XDR OLED, Dynamic Island thông minh, độ sáng ngoài trời lên đến 2000 nit\n"
                + "- Chip xử lý: Apple A16 Bionic (6 nhân CPU, 5 nhân GPU) vận hành ổn định, mượt mà và mát máy\n"
                + "- RAM & Bộ nhớ: RAM 6GB · Bộ nhớ trong 128GB\n"
                + "- Camera sau: 48MP chính (zoom quang 2x chuẩn nét) + 12MP góc siêu rộng, tự động ghi nhận độ sâu ảnh Chân dung\n"
                + "- Camera trước: 12MP TrueDepth, mở khóa Face ID nhanh trong điều kiện thiếu sáng\n"
                + "- Pin & Sạc: Xem video đến 20 giờ, cổng USB-C dùng chung cáp sạc, hỗ trợ sạc nhanh 20W & MagSafe\n"
                + "- Kết nối & Tính năng: 5G tốc độ cao, Wi-Fi 6, 1 Nano SIM + eSIM, Phát hiện va chạm\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68, trọng lượng 171g · Hàng VN/A nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Các bạn nữ, sinh viên và người dùng muốn nâng cấp lên thiết kế Dynamic Island, cổng USB-C và camera 48MP đẹp mắt với tầm giá dễ tiếp cận.\n"
                + "Trong hộp gồm: iPhone 15 128GB Hồng Pastel nguyên seal, cáp USB-C bện dù 1m chính hãng Apple.");

        map.put("IP08-64-GD",
                "Biểu tượng thiết kế kinh điển nhỏ gọn với mặt lưng kính Vàng Gold sang trọng, nút Home Touch ID siêu nhạy và hỗ trợ sạc không dây chuẩn Qi tiện lợi.\n"
                + "Trọng lượng siêu nhẹ chỉ 148g dễ dàng bỏ túi và thao tác trọn vẹn bằng một tay, mang lại độ ổn định đặc trưng của iOS cho nhu cầu nghe gọi, nhắn tin, ngân hàng và máy phụ tin cậy.\n"
                + "- Thiết kế & Chất liệu: Khung nhôm 7000 Series, mặt lưng kính bóng Vàng Gold, nút Home cảm ứng lực Touch ID\n"
                + "- Màn hình: 4.7 inch Retina HD IPS True Tone, dải màu rộng P3 hiển thị tự nhiên dịu mắt\n"
                + "- Chip xử lý: Apple A11 Bionic 6 nhân ổn định cho tác vụ liên lạc, học tập và giải trí nhẹ\n"
                + "- RAM & Bộ nhớ: RAM 2GB · Bộ nhớ trong 64GB tiêu chuẩn\n"
                + "- Camera sau: 12MP (f/1.8) chống rung quang học OIS, quay video 4K 60fps sắc nét\n"
                + "- Camera trước: 7MP FaceTime HD hỗ trợ Retina Flash\n"
                + "- Pin & Sạc: Hỗ trợ sạc nhanh USB-C PD (50% trong 30 phút) và sạc không dây chuẩn Qi\n"
                + "- Kết nối & Bảo mật: 4G LTE, Wi-Fi ac, Apple Pay, bảo mật vân tay Touch ID thế hệ 2 cực nhanh\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP67, trọng lượng 148g · Kiểm định kỹ thuật chuẩn, bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Học sinh, người lớn tuổi yêu thích nút Home vân tay quen thuộc, hoặc người cần một chiếc iPhone phụ nhỏ gọn, ổn định để nghe gọi và xác thực ứng dụng.\n"
                + "Trong hộp gồm: iPhone 8 64GB Vàng Gold, cáp sạc chính hãng, que lấy SIM và phiếu kích hoạt bảo hành điện tử.");

        map.put("IP11-128-PR",
                "Chiếc iPhone quốc dân màu Tím Pastel trẻ trung được ưa chuộng hàng đầu tầm giá dưới 10 triệu với camera kép góc siêu rộng, Face ID nhạy và pin bền bỉ.\n"
                + "Chip Apple A13 Bionic cùng dung lượng 128GB rộng rãi đáp ứng mượt mà nhu cầu học tập, lướt mạng xã hội, quay video 4K 60fps và chụp ảnh góc rộng nhóm bạn cực kỳ tiện lợi.\n"
                + "- Thiết kế & Chất liệu: Khung nhôm bo cong êm ái, mặt lưng kính bóng màu Tím Pastel cá tính\n"
                + "- Màn hình: 6.1 inch Liquid Retina HD IPS trung thực, True Tone tự cân bằng trắng bảo vệ mắt\n"
                + "- Chip xử lý: Apple A13 Bionic mạnh mẽ, cân mượt ứng dụng văn phòng, mạng xã hội và giải trí\n"
                + "- RAM & Bộ nhớ: RAM 4GB · Bộ nhớ 128GB gấp đôi bản tiêu chuẩn, lưu ảnh thoải mái\n"
                + "- Camera sau: Cụm camera kép 12MP (Chính OIS + Góc siêu rộng 120°), hỗ trợ Night Mode chụp đêm sáng rõ\n"
                + "- Camera trước: 12MP TrueDepth quay 4K 60fps và quay chậm Slofie độc đáo, mở khóa Face ID\n"
                + "- Pin & Sạc: Xem video đến 17 giờ, hỗ trợ sạc nhanh 20W và sạc không dây chuẩn Qi\n"
                + "- Kết nối & Tính năng: Wi-Fi 6, 4G LTE, 1 Nano SIM + eSIM, âm thanh Dolby Atmos\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68, trọng lượng 194g · Chính hãng VN/A bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Học sinh, sinh viên và người dùng muốn bước vào hệ sinh thái Apple với mức giá mềm nhưng vẫn có màn hình lớn 6.1 inch, camera góc rộng và 128GB bộ nhớ.\n"
                + "Trong hộp gồm: iPhone 11 128GB Tím Pastel, cáp sạc chính hãng và tài liệu hướng dẫn sử dụng.");

        map.put("IP12-128-BL",
                "Màn hình OLED 6,1 inch, chip A14 Bionic và kết nối 5G trong thiết kế cạnh phẳng, hỗ trợ sạc không dây MagSafe.\n"
                + "Nhẹ hơn và mỏng hơn đáng kể so với iPhone 11 (chỉ 164g), nâng cấp kính Ceramic Shield chống va đập cùng khả năng quay phim Dolby Vision HDR giúp trải nghiệm hiển thị lẫn cầm nắm đều cao cấp hơn hẳn.\n"
                + "- Thiết kế & Chất liệu: Khung nhôm vát phẳng vuông vức màu Xanh Dương nổi bật, kính trước Ceramic Shield siêu bền\n"
                + "- Màn hình: 6.1 inch Super Retina XDR OLED (2532 × 1170), độ tương phản 2.000.000:1, độ sáng đỉnh 1200 nit\n"
                + "- Chip xử lý: Apple A14 Bionic tiến trình 5nm mượt mà và tiết kiệm năng lượng\n"
                + "- RAM & Bộ nhớ: RAM 4GB · Bộ nhớ trong 128GB thoải mái cài đặt ứng dụng & lưu ảnh\n"
                + "- Camera sau: Camera kép 12MP (Chính f/1.6 + Siêu rộng), hỗ trợ Night Mode cả 2 ống kính & Deep Fusion\n"
                + "- Camera trước: 12MP TrueDepth hỗ trợ Night Mode selfie và quay HDR Dolby Vision\n"
                + "- Pin & Sạc: Xem video đến 17 giờ, hỗ trợ sạc nhanh 20W và sạc hít nam châm MagSafe 15W\n"
                + "- Kết nối & Tính năng: 5G tốc độ cao, Wi-Fi 6, 1 Nano SIM + eSIM, Face ID bảo mật\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68 (sâu 6m), siêu nhẹ chỉ 164g · Chính hãng VN/A bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Người dùng yêu thích thiết kế viền vuông sang trọng, màn hình OLED đen sâu sắc nét, 5G và MagSafe trong ngân sách khoảng 11 triệu.\n"
                + "Trong hộp gồm: iPhone 12 128GB Xanh Dương nguyên seal và cáp sạc chính hãng Apple.");

        map.put("IP13-128-MN",
                "Mẫu iPhone tầm trung bán chạy hàng đầu với sắc Đêm Xanh Thẳm lịch lãm, camera đặt chéo chống rung cảm biến Sensor-Shift và thời lượng pin ấn tượng.\n"
                + "Cảm biến camera chính lớn hơn thu sáng tốt hơn 47%, kết hợp chip A15 Bionic cực kỳ ổn định và viên pin cải tiến giúp iPhone 13 trở thành lựa chọn bền bỉ và giữ giá tốt nhất phân khúc.\n"
                + "- Thiết kế & Chất liệu: Khung nhôm vuông vức màu Đêm Xanh Thẳm (Midnight), mặt lưng kính cường lực, tai thỏ gọn hơn 20%\n"
                + "- Màn hình: 6.1 inch Super Retina XDR OLED, độ sáng tiêu chuẩn 800 nit (đỉnh HDR 1200 nit), kính Ceramic Shield\n"
                + "- Chip xử lý: Apple A15 Bionic 5nm hiệu năng ổn định nhiều năm, tối ưu nhiệt độ tốt\n"
                + "- RAM & Bộ nhớ: RAM 4GB · Bộ nhớ trong 128GB tiêu chuẩn\n"
                + "- Camera sau: Camera kép 12MP đặt chéo tích hợp chống rung cảm biến Sensor-Shift OIS, quay Chế độ Điện ảnh (Cinematic Mode)\n"
                + "- Camera trước: 12MP TrueDepth sắc nét, hỗ trợ Photographic Styles và Face ID\n"
                + "- Pin & Sạc: Thời lượng xem video lên đến 19 giờ, sạc nhanh 20W và MagSafe 15W\n"
                + "- Kết nối & Tính năng: 5G, Wi-Fi 6, hỗ trợ 2 eSIM hoạt động song song hoặc 1 Nano SIM + eSIM\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68, trọng lượng 174g · Hàng VN/A chính hãng bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Khách hàng tìm kiếm một chiếc iPhone chính hãng VN/A mới tinh, pin trâu, chụp ảnh quay phim ổn định và bền bỉ nhất tầm giá 13 triệu.\n"
                + "Trong hộp gồm: iPhone 13 128GB Đêm Xanh Thẳm nguyên seal, cáp sạc chính hãng và tài liệu hướng dẫn.");

        map.put("IP14-128-SL",
                "Nâng cấp mạnh mẽ lên RAM 6GB, GPU 5 nhân và thuật toán Photonic Engine chụp đêm sắc nét trong thân máy màu Ánh Sao (Starlight) thanh lịch.\n"
                + "Bổ sung chế độ quay Hành Động (Action Mode) chống rung như gimbal cùng tính năng an toàn Phát hiện va chạm, giúp iPhone 14 vận hành đa nhiệm mượt mà hơn hẳn thế hệ trước.\n"
                + "- Thiết kế & Chất liệu: Khung nhôm chuẩn hàng không màu Ánh Sao tinh khiết, kính bảo vệ Ceramic Shield\n"
                + "- Màn hình: 6.1 inch Super Retina XDR OLED, độ sáng đỉnh 1200 nit, chuẩn màu rực rỡ\n"
                + "- Chip xử lý: Apple A15 Bionic phiên bản 5 nhân GPU (tương đương 13 Pro), xử lý đồ họa mượt hơn\n"
                + "- RAM & Bộ nhớ: RAM 6GB nâng cấp đa nhiệm giữ ứng dụng lâu · Bộ nhớ trong 128GB\n"
                + "- Camera sau: Camera kép 12MP khẩu độ lớn f/1.5, Photonic Engine cải thiện ảnh thiếu sáng, Action Mode chống rung hành động\n"
                + "- Camera trước: 12MP TrueDepth lần đầu có lấy nét tự động (Autofocus) cho ảnh selfie nhóm siêu nét\n"
                + "- Pin & Sạc: Thời lượng xem video lên đến 20 giờ, sạc nhanh 20W và MagSafe 15W\n"
                + "- Kết nối & An toàn: 5G, Wi-Fi 6, Bluetooth 5.3, tính năng Phát hiện va chạm (Crash Detection)\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68, trọng lượng 172g · Chính hãng VN/A bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Người dùng cần khả năng đa nhiệm mượt hơn với RAM 6GB, hay quay video di chuyển nhiều và thích sắc trắng Ánh Sao sang trọng.\n"
                + "Trong hộp gồm: iPhone 14 128GB Ánh Sao nguyên seal và cáp sạc chính hãng Apple.");

        map.put("IP17-AIR-256",
                "Thân titan mỏng 5,64 mm, màn hình OLED 6,5 inch và chip A19 Pro cho trải nghiệm xem rộng mà vẫn gọn tay.\n"
                + "Độ mỏng ấn tượng khoảng 5,64 mm kết hợp màn hình rộng 6,5 inch viền siêu mảnh mang lại cảm giác cầm nắm nhẹ bẫng, thanh thoát như một món phụ kiện thời trang công nghệ cao cấp.\n"
                + "- Thiết kế & Chất liệu: Thân máy siêu mỏng ~5,64 mm, khung Titanium Grade 5 màu Xanh Băng (Sky Blue) \n"
                + "- Màn hình: 6,5 inch Super Retina XDR OLED ProMotion 120Hz, Always-On Display, độ sáng đỉnh 3000 nit chống chói\n"
                + "- Chip xử lý & AI: Apple A19 Pro tối ưu toàn diện Apple Intelligence thế hệ mới\n"
                + "- RAM & Bộ nhớ: RAM 12GB đa nhiệm cực mượt · Bộ nhớ trong 256GB NVMe tốc độ cao\n"
                + "- Camera sau: 48MP Fusion thiết kế thanh ngang tinh giản, hỗ trợ Telephoto 2x chuẩn quang học và chụp đêm sắc nét\n"
                + "- Camera trước: 18 MP Center Stage, tự căn khung hình khi gọi video\n"
                + "- Pin & Sạc: Tối ưu năng lượng cả ngày, cổng USB-C, sạc nhanh và sạc không dây MagSafe 20W\n"
                + "- Kết nối & Tính năng: Wi-Fi 7, 5G tốc độ cao, nút Action & Camera Control, eSIM tiện lợi\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68 · Hàng chính hãng Apple VN/A nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Người dùng yêu cái đẹp, thích màn hình lớn 120Hz nhưng ghét cảm giác nặng nề của máy Pro Max và muốn trải nghiệm thiết kế siêu mỏng tiên phong của Apple.\n"
                + "Trong hộp gồm: iPhone 17 Air 256GB Titan Xanh Băng nguyên seal, cáp USB-C bện dù 1m chính hãng và tài liệu hướng dẫn.");

        map.put("IP17P-256-TS",
                "Thiết kế nhôm nguyên khối màu bạc hoàn toàn mới với cụm camera ngang ấn tượng, tản nhiệt buồng hơi Vapor Chamber và hệ thống 3 camera đều 48MP.\n"
                + "Sức mạnh từ chip Apple A19 Pro kết hợp RAM 12GB giúp xử lý trơn tru tác vụ AI cục bộ, chỉnh sửa video 4K ProRes và chiến game khung hình cao liên tục mà vẫn mát mẻ trong thân máy 6.3 inch gọn tay.\n"
                + "- Thiết kế & Chất liệu: Khung nhôm nguyên khối màu bạc (Silver), cụm camera ngang nổi bật, kính chống trầy thế hệ mới\n"
                + "- Màn hình: 6.3 inch Super Retina XDR OLED ProMotion 1–120Hz, lớp phủ chống phản chiếu, độ sáng đỉnh 2600–3000 nit\n"
                + "- Chip xử lý & AI: Apple A19 Pro 3nm tích hợp hệ thống tản nhiệt buồng hơi Vapor Chamber duy trì hiệu năng đỉnh lâu dài\n"
                + "- RAM & Bộ nhớ: RAM 12GB chuẩn AI Pro · Bộ nhớ trong 256GB tốc độ cao\n"
                + "- Camera sau: Bộ 3 camera 48MP đồng bộ (48MP Fusion + 48MP Ultra Wide + 48MP Telephoto zoom quang học sắc nét)\n"
                + "- Camera trước: 18 MP Center Stage cho selfie và livestream\n"
                + "- Pin & Sạc: Thời lượng pin cải thiện mạnh cả ngày dài, sạc nhanh USB-C & MagSafe 25W\n"
                + "- Kết nối & Tính năng: USB-C 10Gb/s, Wi-Fi 7, 5G, nút Action & Camera Control, quay Dual Capture\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68 · Chính hãng Apple VN/A nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Người dùng chuyên nghiệp cần bộ 3 camera 48MP toàn diện, tản nhiệt buồng hơi mạnh mẽ và RAM 12GB trong kích thước 6.3 inch dễ bỏ túi.\n"
                + "Trong hộp gồm: iPhone 17 Pro 256GB Titan Bạc nguyên seal, cáp sạc USB-C bện dù 1m chính hãng và hướng dẫn sử dụng.");

        map.put("IP17PM-256-TS",
                "Đỉnh cao nhiếp ảnh và hiệu năng dòng 17 Series với màn hình cực đại 6.9 inch, cụm 3 camera 48MP toàn dải tiêu cự, khung nhôm màu bạc và viên pin bền bỉ hàng đầu.\n"
                + "Sự kết hợp giữa chip A19 Pro, RAM 12GB và hệ thống tản nhiệt buồng hơi giúp mọi tác vụ từ quay dựng phim 4K ProRes, chơi game AAA đến xử lý Apple Intelligence đều diễn ra mượt mà tuyệt đối.\n"
                + "- Thiết kế & Chất liệu: Khung nhôm nguyên khối màu bạc (Silver), cụm camera ngang biểu tượng thế hệ 17 Pro\n"
                + "- Màn hình: 6.9 inch Super Retina XDR OLED ProMotion 1–120Hz, chống chói nâng cấp, độ sáng đỉnh tới 3000 nit\n"
                + "- Chip xử lý & AI: Apple A19 Pro 3nm + tản nhiệt buồng hơi Vapor Chamber giữ hiệu năng ổn định không tụt xung\n"
                + "- RAM & Bộ nhớ: RAM 12GB · Bộ nhớ trong 256GB NVMe tốc độ cao\n"
                + "- Camera sau: 48MP Fusion + 48MP Ultra Wide + 48MP Telephoto zoom quang học cực nét, hỗ trợ quay video ProRes & Log\n"
                + "- Camera trước: 18 MP Center Stage cho chất lượng ảnh selfie & họp trực tuyến sắc nét\n"
                + "- Pin & Sạc: Thời lượng xem video lên đến 36 giờ, sạc nhanh USB-C và sạc không dây MagSafe 25W\n"
                + "- Kết nối & Tính năng: USB-C chuẩn USB 3 (10Gb/s), Wi-Fi 7, 5G, nút Camera Control & Action Button\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68 · Hàng chính hãng Apple VN/A nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Tín đồ công nghệ, nhà sáng tạo nội dung và doanh nhân muốn chiếc iPhone 17 toàn diện nhất về màn hình 6.9 inch, camera zoom 48MP và thời lượng pin dài.\n"
                + "Trong hộp gồm: iPhone 17 Pro Max 256GB Titan Bạc nguyên seal, cáp USB-C bện dù 1m và tài liệu hướng dẫn.");

        map.put("IP18PM-512-CB",
                "Siêu phẩm đầu bảng thế hệ mới iPhone 18 Pro Max 512GB Titan Đen Vũ Trụ: chip Apple A20 Pro tiến trình 2nm đột phá, camera khẩu độ biến thiên cơ học và Tandem OLED.\n"
                + "Được chế tác cho những chuẩn mực khắt khe nhất với màn hình 6.9 inch sáng rực rỡ 3000 nit, hệ thống 3 ống kính 48MP kiểm soát ánh sáng như máy ảnh chuyên nghiệp và viên pin Silicon-Carbon siêu bền.\n"
                + "- Thiết kế & Chất liệu: Khung Titan Đen Vũ Trụ (Cosmic Black) phủ chống xước PVD, mặt kính thế hệ mới siêu bền\n"
                + "- Màn hình: 6.9 inch Tandem OLED LTPO ProMotion 1–120Hz viền siêu mảnh, độ sáng đỉnh 3000 nit, chống phản chiếu\n"
                + "- Chip xử lý & AI: Apple A20 Pro tiến trình 2nm đột phá hiệu năng & tiết kiệm điện, tối ưu Apple Intelligence Pro\n"
                + "- RAM & Bộ nhớ: RAM 12GB băng thông cao · Bộ nhớ 512GB NVMe thoải mái quay ProRes 4K 120fps / 8K\n"
                + "- Camera sau: 48MP chính khẩu độ biến thiên cơ học + 48MP Ultra Wide + 48MP Periscope Telephoto zoom quang siêu xa\n"
                + "- Camera trước: 24MP TrueDepth ẩn gọn tinh tế, Face ID siêu nhanh mọi góc độ\n"
                + "- Pin & Sạc: Pin công nghệ Silicon-Carbon cho thời lượng xem video tới 39 giờ, sạc nhanh 40W & MagSafe 25W+\n"
                + "- Kết nối & Tính năng: USB-C Thunderbolt/USB 3 tốc độ cao, Wi-Fi 7, 5G Advanced, tản nhiệt buồng hơi kép\n"
                + "- Kháng nước & Bảo hành: Chuẩn IP68 · Chính hãng Apple VN/A nguyên seal, bảo hành VIP điện tử 12 tháng 1 đổi 1\n"
                + "Đối tượng phù hợp: Doanh nhân, người yêu công nghệ tiên phong và nhà sáng tạo chuyên nghiệp muốn sở hữu cấu hình 512GB mạnh nhất, đẳng cấp nhất của hệ sinh thái iPhone.\n"
                + "Trong hộp gồm: iPhone 18 Pro Max 512GB Titan Đen Vũ Trụ nguyên seal, cáp USB-C bện dù đen chính hãng và sách hướng dẫn.");

        map.put("IPDUO-512-SW",
                "Tuyệt tác màn hình gập thế hệ mới iPhone Duo Fold 512GB Star White: thiết kế bản lề Titan siêu mảnh không nếp gấp, màn hình kép Tandem OLED 7.8 inch mượt 120Hz và chip Apple A19 Pro.\n"
                + "Kết hợp hoàn hảo giữa sự gọn nhẹ của iPhone khi gập gọn và không gian đa nhiệm chia đôi cửa sổ chuẩn iPad mini khi mở ra, phủ lớp kính nhám Star White thanh lịch.\n"
                + "- Thiết kế & Bản lề: Khung Titan Trắng Ánh Sao (Star White), bản lề giọt nước hợp kim lỏng siêu bền gập mở 500.000 lần\n"
                + "- Màn hình trong & ngoài: Màn hình chính gập 7.8 inch Tandem OLED ProMotion 1–120Hz + màn hình ngoài 6.2 inch Ceramic Shield\n"
                + "- Chip xử lý & AI: Apple A19 Pro tối ưu đa nhiệm chia đôi màn hình, xử lý Apple Intelligence tốc độ tức thì\n"
                + "- RAM & Bộ nhớ: RAM 12GB · Bộ nhớ 512GB NVMe tốc độ cao lưu trữ thoải mái video 4K ProRes\n"
                + "- Camera sau: Hệ thống camera kép Pro 48MP xếp ngang tinh tế (48MP Fusion + 48MP Ultra Wide Macro)\n"
                + "- Pin & Sạc: Pin kép mật độ cao 4850mAh, sạc nhanh USB-C 35W và sạc không dây MagSafe 25W\n"
                + "- Bảo hành: Chính hãng Apple VN/A nguyên seal mới 100%, bảo hành điện tử VIP 12 tháng\n"
                + "Đối tượng phù hợp: Doanh nhân, nhà sáng tạo và người dùng yêu thích công nghệ màn hình gập đỉnh cao của Apple.\n"
                + "Trong hộp gồm: iPhone Duo Fold 512GB Star White nguyên seal, cáp USB-C bện dù 1m và sách hướng dẫn.");

        map.put("IPAD-PRO-M4",
                "Tuyệt tác máy tính bảng mỏng nhất lịch sử Apple (chỉ 5.3mm) với màn hình Tandem OLED Ultra Retina XDR đẹp xuất sắc và sức mạnh đột phá từ chip Apple M4.\n"
                + "Mang đến độ tương phản sâu thẳm chuẩn phòng dựng phim cùng trọng lượng siêu nhẹ 444g, biến mọi quán cà phê hay chuyến công tác thành studio thiết kế và biên tập di động thực thụ.\n"
                + "- Thiết kế & Trọng lượng: Nhôm tái chế nguyên khối màu Đen Không Gian siêu mỏng 5.3mm, trọng lượng chỉ 444g\n"
                + "- Màn hình: 11 inch Ultra Retina XDR Tandem OLED (2420 × 1668), ProMotion 120Hz, độ sáng đỉnh HDR 1600 nit\n"
                + "- Chip xử lý & Đồ họa: Apple M4 (9 nhân CPU, 10 nhân GPU Ray Tracing, 16 nhân Neural Engine) dựng 4K & 3D siêu mượt\n"
                + "- RAM & Bộ nhớ: RAM 8GB · Bộ nhớ trong 256GB chuẩn tốc độ cao\n"
                + "- Camera & Âm thanh: Camera sau 12MP + cảm biến LiDAR, camera trước 12MP cạnh ngang Center Stage, 4 loa stereo sống động\n"
                + "- Phụ kiện tương thích: Hỗ trợ Apple Pencil Pro (phản hồi xúc giác, xoay thân bút) và Magic Keyboard nhôm mới\n"
                + "- Pin & Cổng kết nối: Pin dùng liên tục đến 10 giờ, cổng Thunderbolt / USB 4 (40Gb/s) xuất màn hình rời 6K, Wi-Fi 6E\n"
                + "- Bảo mật & Bảo hành: Mở khóa khuôn mặt Face ID · Chính hãng Apple nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Designer, họa sĩ minh họa, biên tập viên video và người dùng doanh nhân cần máy tính bảng nhỏ gọn 11 inch có màn hình và hiệu năng số 1 thế giới.\n"
                + "Trong hộp gồm: iPad Pro M4 11 inch 256GB nguyên seal, cáp sạc USB-C bện dù 1m và củ sạc nhanh Apple 20W.");

        map.put("IPAD-PRO-M4-13",
                "Trạm làm việc di động đỉnh cao với màn hình lớn 13 inch Tandem OLED siêu mỏng kỷ lục 5.1mm và dung lượng 512GB rộng rãi cho công việc sáng tạo chuyên sâu.\n"
                + "Khi kết hợp cùng Magic Keyboard và Apple Pencil Pro, iPad Pro M4 13 inch dễ dàng thay thế laptop trong các tác vụ thiết kế bản vẽ, dựng phim Final Cut Pro, chỉnh ảnh RAW và trình chiếu khách hàng.\n"
                + "- Thiết kế & Trọng lượng: Mỏng kỷ lục chỉ 5.1mm, hoàn thiện Bạc Silver thanh lịch, trọng lượng siêu nhẹ 579g\n"
                + "- Màn hình: 13 inch Ultra Retina XDR Tandem OLED (2752 × 2064), tương phản 2.000.000:1, chuẩn màu P3 & ProMotion 120Hz\n"
                + "- Chip xử lý & Đồ họa: Apple M4 hiệu năng ngang laptop cao cấp, tăng tốc phần cứng ProRes, H.264, HEVC và AV1\n"
                + "- RAM & Bộ nhớ: RAM 8GB · Bộ nhớ 512GB cực rộng lưu file thiết kế, dự án video 4K và tài liệu lớn\n"
                + "- Camera & Âm thanh: Camera 12MP + LiDAR quét 3D, camera trước 12MP cạnh ngang, hệ thống 4 loa studio + 4 micro\n"
                + "- Phụ kiện tương thích: Tương thích trọn vẹn Apple Pencil Pro và Magic Keyboard 13 inch mới\n"
                + "- Pin & Cổng kết nối: Pin 10 giờ lướt web/làm việc, Thunderbolt / USB 4 (40Gb/s), Wi-Fi 6E\n"
                + "- Bảo mật & Bảo hành: Face ID bảo mật cao · Hàng chính hãng Apple nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Kiến trúc sư, nhà thiết kế đồ họa, nhiếp ảnh gia và lãnh đạo cần màn hình lớn 13 inch chuẩn màu tuyệt đối cùng dung lượng 512GB chuyên nghiệp.\n"
                + "Trong hộp gồm: iPad Pro M4 13 inch 512GB nguyên seal, cáp USB-C bện dù 1m và bộ tiếp hợp nguồn Apple 20W.");

        map.put("IPAD-AIR-M2",
                "Chiếc iPad quốc dân cho sinh viên, dân văn phòng và sáng tạo nội dung với chip Apple M2 mạnh mẽ, thiết kế nhôm nguyên khối Ánh Sao và mức giá hợp lý.\n"
                + "Dễ dàng ghi chú bài giảng, vẽ minh họa, xử lý đa nhiệm chia đôi màn hình và gọi họp trực tuyến sắc nét nhờ camera trước 12MP chuyển sang cạnh ngang cực kỳ tiện lợi.\n"
                + "- Thiết kế & Trọng lượng: Nhôm nguyên khối màu Ánh Sao (Starlight) mỏng 6.1mm, nhẹ 462g gọn gàng trong balo\n"
                + "- Màn hình: 11 inch Liquid Retina IPS (2360 × 1640), phủ chống phản chiếu, dải màu P3 và True Tone dịu mắt\n"
                + "- Chip xử lý & Đồ họa: Apple M2 (8 nhân CPU, 9 nhân GPU, 16 nhân Neural Engine) chạy mượt GoodNotes, Canva, CapCut\n"
                + "- RAM & Bộ nhớ: RAM 8GB đa nhiệm Stage Manager mượt mà · Bộ nhớ trong 128GB (gấp đôi đời trước)\n"
                + "- Camera & Âm thanh: Camera sau 12MP, camera trước 12MP đặt cạnh ngang hỗ trợ Center Stage, loa stereo sống động\n"
                + "- Phụ kiện tương thích: Hỗ trợ Apple Pencil Pro, Apple Pencil USB-C và Magic Keyboard\n"
                + "- Pin & Cổng kết nối: Pin dùng liên tục 10 giờ, cổng USB-C 10Gb/s, Wi-Fi 6E tốc độ cao\n"
                + "- Bảo mật & Bảo hành: Cảm biến vân tay Touch ID tích hợp nút nguồn · Chính hãng Apple bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Sinh viên đại học, giáo viên, dân văn phòng và người mới làm quen hệ sinh thái iPad cần hiệu năng mạnh mẽ chip M2 với chi phí tối ưu.\n"
                + "Trong hộp gồm: iPad Air M2 11 inch 128GB nguyên seal, cáp USB-C bện dù 1m và củ sạc nhanh 20W chính hãng.");

        map.put("IPAD-AIR-M2-13",
                "Không gian hiển thị rộng hơn 30% so với bản 11 inch, giúp chia đôi màn hình học tập, đọc giáo trình PDF và làm việc bảng tính cực thoải mái.\n"
                + "Trang bị chip Apple M2, bộ nhớ 256GB rộng rãi cùng hệ thống loa stereo có âm trầm mạnh gấp đôi, mang lại trải nghiệm làm việc và giải trí cỡ lớn với giá tiết kiệm hơn nhiều so với dòng Pro.\n"
                + "- Thiết kế & Trọng lượng: Nhôm nguyên khối Ánh Sao thanh lịch, mỏng 6.1mm, trọng lượng 617g\n"
                + "- Màn hình: 13 inch Liquid Retina (2732 × 2048), độ sáng cao 600 nit, lớp phủ chống chói chuẩn màu P3\n"
                + "- Chip xử lý & Đồ họa: Apple M2 (8 nhân CPU, 9 nhân GPU) tối ưu đa nhiệm nhiều cửa sổ và chỉnh sửa ảnh/video\n"
                + "- RAM & Bộ nhớ: RAM 8GB · Bộ nhớ trong 256GB thoải mái lưu tài liệu, bài giảng và video chất lượng cao\n"
                + "- Camera & Âm thanh: Camera trước 12MP cạnh ngang Center Stage, hệ thống loa stereo nằm ngang tăng gấp đôi âm bass\n"
                + "- Phụ kiện tương thích: Hỗ trợ Apple Pencil Pro, Apple Pencil USB-C và Magic Keyboard 13 inch\n"
                + "- Pin & Cổng kết nối: Pin 10 giờ bền bỉ, cổng USB-C 10Gb/s xuất màn hình rời 6K, Wi-Fi 6E\n"
                + "- Bảo mật & Bảo hành: Touch ID trên nút nguồn · Chính hãng Apple nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Sinh viên y/luật/kiến trúc, người làm văn phòng thường xuyên đọc tài liệu A4, chỉnh sửa slide hoặc thích xem phim trên màn hình iPad lớn 13 inch.\n"
                + "Trong hộp gồm: iPad Air M2 13 inch 256GB nguyên seal, cáp USB-C bện dù 1m và củ sạc Apple 20W.");

        map.put("MBA-M3-13",
                "Chiếc laptop mỏng nhẹ số 1 cho lập trình viên, sinh viên và doanh nhân: thiết kế không quạt êm ái tuyệt đối, nâng cấp sẵn 16GB RAM và pin bền bỉ 18 giờ.\n"
                + "Khung nhôm tái chế sắc Đêm Xanh Thẳm sang trọng chỉ nặng 1.24kg kết hợp hiệu năng Apple M3 giúp chạy mượt IntelliJ IDEA, VS Code, Docker nhẹ, trình duyệt nhiều tab và họp trực tuyến cả ngày không cần mang sạc.\n"
                + "- Thiết kế & Trọng lượng: Nhôm nguyên khối màu Đêm Xanh Thẳm (Midnight), mỏng chỉ 1.13cm, siêu nhẹ 1.24kg\n"
                + "- Màn hình: 13.6 inch Liquid Retina (2560 × 1664), hỗ trợ 1 tỷ màu, độ sáng 500 nit, dải màu P3 & True Tone\n"
                + "- Chip xử lý & GPU: Apple M3 3nm (8 nhân CPU, 8 nhân GPU hỗ trợ Ray Tracing, 16 nhân Neural Engine)\n"
                + "- RAM & Ổ cứng SSD: 16GB Unified Memory đa nhiệm mượt mà + 256GB SSD tốc độ cao\n"
                + "- Bàn phím & Âm thanh: Magic Keyboard đèn nền kèm Touch ID, 4 loa hỗ trợ Spatial Audio, webcam FaceTime HD 1080p\n"
                + "- Cổng kết nối: Sạc nam châm MagSafe 3, 2 cổng Thunderbolt / USB 4, jack tai nghe 3.5mm, xuất tối đa 2 màn hình rời khi gập máy\n"
                + "- Pin & Sạc: Thời lượng pin lên đến 18 giờ, Wi-Fi 6E, Bluetooth 5.3, hỗ trợ sạc nhanh\n"
                + "- Hệ điều hành & Bảo hành: macOS tối ưu đồng bộ iPhone/iPad · Chính hãng Apple Việt Nam (SA/A), bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Sinh viên CNTT/kinh tế, nhân viên văn phòng và người thường xuyên di chuyển cần chiếc MacBook gọn nhẹ, pin trâu, 16GB RAM chuẩn dùng lâu dài.\n"
                + "Trong hộp gồm: MacBook Air M3 13 inch 16GB/256GB nguyên seal, cáp USB-C sang MagSafe 3 đồng màu 2m và củ sạc Apple 30W.");

        map.put("MBA-M3-13-512",
                "Phiên bản nâng cấp SSD 512GB băng thông kép kết hợp GPU 10 nhân và RAM 16GB — cấu hình chuẩn mực cho lập trình Full-Stack và thiết kế sáng tạo di động.\n"
                + "Tốc độ đọc ghi ổ cứng nhanh vượt trội cùng củ sạc kép Apple 35W đi kèm trong hộp giúp bạn sạc đồng thời cả MacBook lẫn iPhone chỉ bằng một củ sạc nhỏ gọn.\n"
                + "- Thiết kế & Trọng lượng: Nhôm nguyên khối siêu mỏng 1.13cm, nhẹ 1.24kg, tản nhiệt thụ động không tiếng ồn quạt\n"
                + "- Màn hình: 13.6 inch Liquid Retina 1 tỷ màu, độ sáng 500 nit, camera FaceTime HD 1080p + 3 micro lọc ồn\n"
                + "- Chip xử lý & GPU: Apple M3 bản đầy đủ (8 nhân CPU, 10 nhân GPU mạnh hơn 25% đồ họa)\n"
                + "- RAM & Ổ cứng SSD: 16GB Unified Memory + 512GB SSD NVMe tốc độ đọc/ghi cao\n"
                + "- Bàn phím & Âm thanh: Magic Keyboard đèn nền, Touch ID siêu nhạy, 4 loa Spatial Audio\n"
                + "- Cổng kết nối: MagSafe 3, 2 cổng Thunderbolt / USB 4, jack 3.5mm trợ kháng cao, Wi-Fi 6E\n"
                + "- Pin & Sạc: Pin đến 18 giờ, đi kèm củ sạc kép Apple 35W Dual USB-C cực tiện lợi\n"
                + "- Hệ điều hành & Bảo hành: macOS bản quyền trọn đời · Chính hãng Apple SA/A bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Lập trình viên, marketer, designer Lightroom/Figma cần ổ cứng 512GB rộng rãi và GPU 10 nhân trong thân máy 13 inch nhỏ gọn.\n"
                + "Trong hộp gồm: MacBook Air M3 13 inch 16GB/512GB nguyên seal, cáp MagSafe 3 bện dù 2m và củ sạc kép Apple 35W.");

        map.put("MBA-M3-15",
                "Trải nghiệm màn hình lớn 15.3 inch rộng rãi để mở song song 2 cửa sổ code hoặc tài liệu trong thân máy siêu mỏng 1.15cm và dàn 6 loa cực sống động.\n"
                + "Sở hữu cấu hình mạnh 16GB RAM, 512GB SSD và GPU 10 nhân nhưng trọng lượng chỉ 1.51kg, giúp làm việc đa nhiệm thoải mái cả ngày mà không cần màn hình phụ.\n"
                + "- Thiết kế & Trọng lượng: Nhôm nguyên khối màu Ánh Sao (Starlight) siêu mỏng 1.15cm, nhẹ chỉ 1.51kg\n"
                + "- Màn hình: 15.3 inch Liquid Retina (2880 × 1864), 1 tỷ màu, độ sáng 500 nit, không gian hiển thị rộng rãi\n"
                + "- Chip xử lý & GPU: Apple M3 3nm (8 nhân CPU, 10 nhân GPU, 16 nhân Neural Engine) vận hành êm ái không tiếng ồn\n"
                + "- RAM & Ổ cứng SSD: 16GB Unified Memory + 512GB SSD NVMe dung lượng rộng cho dự án lớn\n"
                + "- Bàn phím & Âm thanh: Magic Keyboard + Touch ID, hệ thống 6 loa có loa trầm khử lực (Force-Cancelling) hỗ trợ Spatial Audio\n"
                + "- Cổng kết nối: MagSafe 3, 2 cổng Thunderbolt / USB 4, jack 3.5mm, xuất tới 2 màn hình rời khi gập máy\n"
                + "- Pin & Sạc: Thời lượng pin lên đến 18 giờ, Wi-Fi 6E, kèm củ sạc kép Apple 35W Dual USB-C\n"
                + "- Hệ điều hành & Bảo hành: macOS mượt mà · Chính hãng Apple SA/A nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Lập trình viên, kế toán, quản lý dự án và người dùng làm việc nhiều với bảng tính/văn bản thích màn hình lớn 15 inch nhưng vẫn nhẹ nhàng dễ mang đi.\n"
                + "Trong hộp gồm: MacBook Air M3 15 inch 16GB/512GB nguyên seal, cáp MagSafe 3 đồng màu 2m và củ sạc kép 35W.");

        map.put("MBP-M4-14",
                "Cỗ máy hiệu năng chuyên nghiệp MacBook Pro 14 inch chip Apple M4 màu Đen Không Gian với màn hình Mini-LED XDR 120Hz và pin kỷ lục 24 giờ.\n"
                + "Tích hợp hệ thống tản nhiệt chủ động êm ái, đầy đủ cổng kết nối chuyên nghiệp (HDMI, khe thẻ SD, 3 cổng Thunderbolt 4) và camera 12MP Center Stage, sẵn sàng gánh trọn mọi dự án code lớn, AI và dựng phim 4K.\n"
                + "- Thiết kế & Trọng lượng: Nhôm nguyên khối Đen Không Gian (Space Black) phủ anod chống bám vân tay, nặng 1.55kg\n"
                + "- Màn hình: 14.2 inch Liquid Retina XDR Mini-LED (3024 × 1964), ProMotion 120Hz, độ sáng HDR 1600 nit, tương phản 1.000.000:1\n"
                + "- Chip xử lý & GPU: Apple M4 (10 nhân CPU, 10 nhân GPU Ray Tracing, 16 nhân Neural Engine) băng thông bộ nhớ 120GB/s\n"
                + "- RAM & Ổ cứng SSD: 16GB Unified Memory + 512GB SSD tốc độ cao chuyên dụng cho build dự án & render\n"
                + "- Bàn phím & Âm thanh: Magic Keyboard + Touch ID, 6 loa hi-fi Force-Cancelling Spatial Audio, camera 12MP Center Stage\n"
                + "- Cổng kết nối: 3 cổng Thunderbolt 4, cổng HDMI xuất màn hình 8K, khe thẻ nhớ SDXC, MagSafe 3 và jack 3.5mm\n"
                + "- Pin & Sạc: Thời lượng pin kỷ lục lên đến 24 giờ xem video, hỗ trợ sạc nhanh với củ sạc 70W đi kèm\n"
                + "- Hệ điều hành & Bảo hành: macOS tối ưu Apple Intelligence · Chính hãng Apple SA/A nguyên seal, bảo hành điện tử 12 tháng\n"
                + "Đối tượng phù hợp: Kỹ sư phần mềm, nhà phát triển AI/Data, biên tập video, nhiếp ảnh gia và chuyên gia sáng tạo cần màn hình XDR 120Hz chuẩn màu tuyệt đối cùng đủ cổng kết nối.\n"
                + "Trong hộp gồm: MacBook Pro 14 inch M4 Đen Không Gian nguyên seal, cáp USB-C sang MagSafe 3 đen 2m và củ sạc nhanh Apple 70W.");

        map.put("CHG-20W-USBC",
                "Bộ tiếp hợp nguồn USB-C 20W chính hãng Apple giúp sạc nhanh, ổn định dòng điện và bảo vệ tối đa tuổi thọ pin cho iPhone, iPad, Apple Watch và AirPods.\n"
                + "Trang bị mạch điều khiển điện áp chuẩn Apple giúp chống nóng máy, chống loạn cảm ứng và duy trì hiệu suất sạc bền bỉ trong suốt quá trình sử dụng hàng ngày.\n"
                + "- Công suất đầu ra: 20W chuẩn USB-C Power Delivery (PD) — sạc đầy 50% pin iPhone chỉ trong khoảng 30 phút\n"
                + "- Công nghệ an toàn: Mạch kiểm soát dòng & nhiệt độ chính hãng Apple chống quá áp, quá nhiệt và rò điện\n"
                + "- Tương thích thiết bị: Toàn bộ iPhone 8 đến iPhone 18 Pro Max, iPad Air/Pro, AirPods và đế sạc MagSafe\n"
                + "- Thiết kế & Hoàn thiện: Nhựa bóng trắng đặc trưng Apple nhỏ gọn, chân cắm chắc chắn chuẩn ổ điện Việt Nam\n"
                + "- Xuất xứ & Chứng nhận: Hàng chính hãng Apple Việt Nam (VN/A) đầy đủ tem phụ & mã Serial tra cứu\n"
                + "- Chính sách bảo hành: Bảo hành điện tử chính hãng 6 tháng 1 đổi 1 theo mã đơn hàng tại Inventory Pro Store\n"
                + "Đối tượng phù hợp: Mọi khách hàng mua iPhone mới (Apple không tặng kèm củ sạc trong hộp) hoặc cần thêm bộ sạc phụ chính hãng an toàn đặt tại văn phòng.\n"
                + "Trong hộp gồm: 1 củ sạc nhanh Apple 20W USB-C nguyên seal hộp (chưa bao gồm dây cáp sạc).");

        map.put("CASE-MS-16PM",
                "Ốp lưng Silicone MagSafe chính hãng Apple cho cảm giác cầm mềm mịn như lụa, bảo vệ toàn diện khung máy và tương thích chính xác nút Camera Control.\n"
                + "Trải qua hàng nghìn giờ kiểm thử thả rơi và chống mài mòn từ Apple, lớp lót Microfiber siêu mịn bên trong ôm khít thân máy giúp chống trầy xước khung Titan hoàn hảo.\n"
                + "- Chất liệu bề mặt: Silicone cao cấp (55% vật liệu tái chế) bề mặt lì mịn êm tay, chống trơn trượt\n"
                + "- Lớp lót bên trong: Vải sợi nhỏ Microfiber êm ái bảo vệ tuyệt đối mặt lưng kính và viền máy khỏi bụi cát\n"
                + "- Công nghệ nổi bật: Tích hợp mặt kính sapphire dẫn truyền cảm ứng mượt mà 100% cho nút Camera Control\n"
                + "- Vòng nam châm MagSafe: Căn chỉnh từ tính chuẩn xác, hít chắc ví MagSafe và hỗ trợ sạc không dây nhanh 25W\n"
                + "- Tương thích thiết bị: Thiết kế vừa khít tuyệt đối chuẩn từng milimet cho dòng iPhone Pro Max\n"
                + "- Chính sách bảo hành: Phụ kiện Apple chính hãng nguyên seal hộp, bảo hành điện tử 6 tháng\n"
                + "Đối tượng phù hợp: Khách hàng vừa mua iPhone Pro Max muốn bảo vệ máy toàn diện ngay từ ngày đầu nhưng vẫn giữ được cảm giác cầm sang trọng và hít sạc MagSafe chắc chắn.\n"
                + "Trong hộp gồm: 1 Ốp lưng Silicone MagSafe chính hãng Apple nguyên hộp.");

        map.put("COMBO-CHG-CASE",
                "Bộ đôi phụ kiện thiết yếu chuẩn Apple (Củ sạc nhanh 20W + Ốp lưng Silicone MagSafe) giúp tiết kiệm ngay 160,000 ₫ so với mua lẻ.\n"
                + "Giải pháp mua 1 lần đầy đủ trọn bộ phụ kiện bảo vệ và sạc nhanh chuẩn chính hãng ngay khi khui hộp iPhone mới, đảm bảo an toàn pin và độ bền ngoại hình tối đa.\n"
                + "- Sản phẩm 1 trong gói: Củ sạc nhanh Apple USB-C 20W Power Delivery chính hãng (sạc 50% pin trong 30 phút)\n"
                + "- Sản phẩm 2 trong gói: Ốp lưng Silicone MagSafe chính hãng lót Microfiber mịn, hỗ trợ nút Camera Control & sạc MagSafe\n"
                + "- Ưu đãi tiết kiệm: Giảm trực tiếp 160,000 ₫ so với giá lẻ và vẫn được cộng dồn áp thêm mã Voucher tại Giỏ hàng\n"
                + "- Cam kết chất lượng: 100% phụ kiện chính hãng Apple VN/A nguyên seal hộp, đầy đủ hóa đơn GTGT\n"
                + "- Tương thích thiết bị: Đồng bộ hoàn hảo với các dòng iPhone cổng USB-C & chuẩn sạc MagSafe\n"
                + "- Chính sách bảo hành: Bảo hành điện tử chính hãng 6 tháng cho cả 2 sản phẩm theo mã đơn hàng\n"
                + "Đối tượng phù hợp: Khách hàng đặt mua iPhone mới muốn sắm gọn đủ bộ sạc nhanh + ốp lưng chính hãng chuẩn Apple với mức giá hời nhất.\n"
                + "Trong hộp gồm: 1 hộp Củ sạc nhanh Apple 20W USB-C nguyên seal + 1 hộp Ốp lưng Silicone MagSafe chính hãng.");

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
                    new BigDecimal("1000000"), 300, "TET_RED_GOLD", start, end, now);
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
