package inventory.model;

import inventory.dao.entity.ProductInfo;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ShopProductView {
    private final ProductInfo product;
    private final String categoryName;
    private final Integer categoryId;
    private final BigDecimal sellPrice;
    private final int availableQty;
    private final int warrantyMonths;
    private final double avgRating;
    private final int reviewCount;

    public ShopProductView(ProductInfo product,
                           String categoryName,
                           Integer categoryId,
                           BigDecimal sellPrice,
                           int availableQty,
                           int warrantyMonths,
                           double avgRating,
                           int reviewCount) {
        this.product = product;
        this.categoryName = categoryName;
        this.categoryId = categoryId;
        this.sellPrice = sellPrice != null ? sellPrice : BigDecimal.ZERO;
        this.availableQty = Math.max(0, availableQty);
        this.warrantyMonths = warrantyMonths > 0 ? warrantyMonths : 12;
        this.avgRating = avgRating;
        this.reviewCount = Math.max(0, reviewCount);
    }

    public ProductInfo getProduct() { return product; }
    public String getCategoryName() { return categoryName; }
    public Integer getCategoryId() { return categoryId; }
    public BigDecimal getSellPrice() { return sellPrice; }
    public int getAvailableQty() { return availableQty; }
    public int getWarrantyMonths() { return warrantyMonths; }
    public double getAvgRating() { return avgRating; }
    public int getReviewCount() { return reviewCount; }

    public boolean isInStock() { return availableQty > 0; }
    public boolean isLowStock() { return availableQty > 0 && availableQty < 10; }
    public boolean isShowCardStockBadge() { return availableQty < 10; }

    public String getStockStatusCode() {
        if (availableQty <= 0) return "OUT_OF_STOCK";
        if (isLowStock()) return "LOW_STOCK";
        return "IN_STOCK";
    }

    public String getStockStatusLabel() {
        if (availableQty <= 0) return "Tạm hết hàng";
        if (isLowStock()) return "Sắp hết hàng (còn " + availableQty + ")";
        return "Sẵn hàng giao ngay";
    }

    public List<String> getAllImages() {
        return product != null ? product.getAllImages() : List.of();
    }

    public String getSecondaryImgUrl() {
        return product != null ? product.getSecondaryImgUrl() : "";
    }

    public String getAllImagesJoined() {
        return product != null ? product.getAllImagesJoined() : "";
    }

    public String getShortSummary() {
        return product != null ? product.getShortSummary() : "";
    }

    public List<String[]> getSpecEntries() {
        return product != null ? product.getSpecEntries() : List.of();
    }

    public List<String> getDescriptionParagraphs() {
        return product != null ? product.getDescriptionParagraphs() : List.of();
    }

    public boolean isFlashSaleEnabled() {
        return product != null && product.isFlashSaleEnabled();
    }

    public int getFlashSaleQty() {
        return product != null ? product.getEffectiveFlashSaleQty() : 0;
    }

    public int getFlashSaleSold() {
        return product != null ? product.getEffectiveFlashSaleSold() : 0;
    }

    public int getFlashSaleRemaining() {
        return product != null ? product.getFlashSaleRemaining() : 0;
    }

    public boolean isFlashSaleSoldOut() {
        return product != null && product.isFlashSaleSoldOut();
    }

    public int getFlashSaleSoldPercent() {
        return product != null ? product.getFlashSaleSoldPercent() : 0;
    }

    public BigDecimal getFlashSaleDisplayPrice() {
        if (product == null) return sellPrice;
        return product.resolveEffectiveFlashPrice(sellPrice);
    }

    public boolean isHasFlashDiscount() {
        return isFlashSaleEnabled() && !isFlashSaleSoldOut()
                && getFlashSaleDisplayPrice().compareTo(sellPrice) < 0;
    }

    public int getFlashDiscountPercent() {
        if (!isHasFlashDiscount() || sellPrice.compareTo(BigDecimal.ZERO) <= 0) return 0;
        BigDecimal diff = sellPrice.subtract(getFlashSaleDisplayPrice());
        return diff.multiply(new BigDecimal("100"))
                .divide(sellPrice, 0, java.math.RoundingMode.HALF_UP)
                .intValue();
    }

    /**
     * Storage / memory variant options tailored per Apple device family.
     * Each map contains: label, delta (long VND), price (BigDecimal), isDefault (boolean).
     */
    public List<Map<String, Object>> getStorageOptions() {
        List<Map<String, Object>> list = new ArrayList<>();
        String name = product != null && product.getName() != null ? product.getName() : "";
        String lower = name.toLowerCase(Locale.ROOT);
        String catLower = categoryName != null ? categoryName.toLowerCase(Locale.ROOT) : "";

        if (lower.contains("macbook") || catLower.contains("macbook")) {
            String[] tiers = {"16GB / 256GB", "16GB / 512GB", "24GB / 1TB"};
            long[] offsets = {0L, 4_500_000L, 10_000_000L};
            int defIdx = lower.contains("1tb") ? 2 : (lower.contains("512gb") ? 1 : 0);
            long baseOffset = offsets[defIdx];
            for (int i = 0; i < tiers.length; i++) {
                list.add(buildStorageOption(tiers[i], offsets[i] - baseOffset, i == defIdx));
            }
            return list;
        }

        if (lower.contains("iphone") && (lower.contains("pro") || lower.contains("16"))) {
            String[] tiers = lower.contains("pro max")
                    ? new String[]{"256GB", "512GB", "1TB"}
                    : new String[]{"128GB", "256GB", "512GB"};
            long[] offsets = lower.contains("pro max")
                    ? new long[]{0L, 3_800_000L, 9_200_000L}
                    : new long[]{0L, 3_000_000L, 7_500_000L};
            int defIdx = 0;
            for (int i = 0; i < tiers.length; i++) {
                if (lower.contains(tiers[i].toLowerCase(Locale.ROOT))) {
                    defIdx = i;
                    break;
                }
            }
            long baseOffset = offsets[defIdx];
            for (int i = 0; i < tiers.length; i++) {
                list.add(buildStorageOption(tiers[i], offsets[i] - baseOffset, i == defIdx));
            }
            return list;
        }

        if (lower.contains("iphone") || lower.contains("ipad") || catLower.contains("iphone") || catLower.contains("ipad")) {
            String[] tiers = {"128GB", "256GB", "512GB"};
            long[] offsets = {0L, 2_800_000L, 6_800_000L};
            int defIdx = lower.contains("512gb") ? 2 : (lower.contains("256gb") ? 1 : 0);
            long baseOffset = offsets[defIdx];
            for (int i = 0; i < tiers.length; i++) {
                list.add(buildStorageOption(tiers[i], offsets[i] - baseOffset, i == defIdx));
            }
            return list;
        }

        if (lower.contains("watch")) {
            list.add(buildStorageOption("GPS + Cellular 49mm", 0L, true));
            list.add(buildStorageOption("Dây Alpine Loop", 500_000L, false));
            list.add(buildStorageOption("Dây Ocean Band", 500_000L, false));
            return list;
        }

        if (lower.contains("airpods")) {
            list.add(buildStorageOption("USB-C Chính hãng", 0L, true));
            list.add(buildStorageOption("Kèm Case MagSafe", 450_000L, false));
            return list;
        }

        // Accessories / Combo
        list.add(buildStorageOption("Bản Tiêu chuẩn VN/A", 0L, true));
        list.add(buildStorageOption("Gói Kèm Cáp C-C 1m", 390_000L, false));
        return list;
    }

    /**
     * Color variants with Apple-accurate hex swatch + preview product image.
     * Each map contains: name, hex, imgUrl, isDefault (boolean).
     */
    public List<Map<String, Object>> getColorOptions() {
        List<Map<String, Object>> list = new ArrayList<>();
        String name = product != null && product.getName() != null ? product.getName() : "";
        String lower = name.toLowerCase(Locale.ROOT);
        String catLower = categoryName != null ? categoryName.toLowerCase(Locale.ROOT) : "";
        List<String> imgs = getAllImages();
        String img0 = !imgs.isEmpty() ? imgs.get(0) : "";
        String img1 = imgs.size() > 1 ? imgs.get(1) : img0;
        String img2 = imgs.size() > 2 ? imgs.get(2) : img0;
        String img3 = imgs.size() > 3 ? imgs.get(3) : img1;

        if (lower.contains("iphone") && lower.contains("pro")) {
            String[] names = {"Titan Sa Mạc", "Titan Tự Nhiên", "Titan Đen", "Titan Trắng"};
            String[] hexes = {"#C8B094", "#A9A6A0", "#2C2D30", "#EAEAE6"};
            String[] thumbs = {
                img0.isEmpty() ? "/assets/img/products/iphone-16-pro-max.jpg" : img0,
                "/assets/img/products/iphone-16-pro.jpg",
                "/assets/img/products/iphone-15-pro-max.jpg",
                img1.isEmpty() ? "/assets/img/products/iphone-16-pro-max-2.jpg" : img1
            };
            int defIdx = lower.contains("tự nhiên") ? 1 : (lower.contains("đen") ? 2 : (lower.contains("trắng") ? 3 : 0));
            for (int i = 0; i < names.length; i++) {
                list.add(buildColorOption(names[i], hexes[i], i == defIdx ? img0 : thumbs[i], i == defIdx));
            }
            return list;
        }

        if (lower.contains("iphone") || catLower.contains("iphone")) {
            String[] names = {"Xanh Lưu Ly", "Hồng Pastel", "Trắng Ánh Sao", "Đen Midnight"};
            String[] hexes = {"#768CE8", "#F3C3D8", "#F2EFEA", "#25272C"};
            String[] thumbs = {
                "/assets/img/products/iphone-16-blue.jpg",
                "/assets/img/products/iphone-15-pink.jpg",
                "/assets/img/products/iphone-16-pro-2.jpg",
                "/assets/img/products/iphone-16-blue-2.jpg"
            };
            int defIdx = lower.contains("hồng") ? 1 : (lower.contains("trắng") ? 2 : (lower.contains("đen") ? 3 : 0));
            for (int i = 0; i < names.length; i++) {
                list.add(buildColorOption(names[i], hexes[i], i == defIdx ? img0 : thumbs[i], i == defIdx));
            }
            return list;
        }

        if (lower.contains("macbook") || catLower.contains("macbook")) {
            String[] names = {"Đêm Xanh Thẳm", "Ánh Sao", "Xám Không Gian", "Bạc Silver"};
            String[] hexes = {"#26303F", "#E6DEC8", "#7B7E84", "#D8DCE2"};
            String[] thumbs = {img0, img1, img2, img3};
            int defIdx = lower.contains("ánh sao") || lower.contains("starlight") ? 1
                    : (lower.contains("xám") ? 2 : (lower.contains("bạc") || lower.contains("silver") ? 3 : 0));
            for (int i = 0; i < names.length; i++) {
                list.add(buildColorOption(names[i], hexes[i], thumbs[i], i == defIdx));
            }
            return list;
        }

        if (lower.contains("ipad") || catLower.contains("ipad")) {
            String[] names = {"Đen Không Gian", "Ánh Sao", "Bạc Silver"};
            String[] hexes = {"#26272B", "#E5DCCB", "#D9DDE3"};
            String[] thumbs = {
                "/assets/img/products/ipad-pro-m4.jpg",
                "/assets/img/products/ipad-air-m2.jpg",
                img1.isEmpty() ? img0 : img1
            };
            int defIdx = lower.contains("air") || lower.contains("ánh sao") ? 1 : (lower.contains("bạc") ? 2 : 0);
            for (int i = 0; i < names.length; i++) {
                list.add(buildColorOption(names[i], hexes[i], i == defIdx ? img0 : thumbs[i], i == defIdx));
            }
            return list;
        }

        // Accessories / Watch / AirPods
        String[] names = lower.contains("ốp") || lower.contains("case")
                ? new String[]{"Xanh Đêm", "Đen Bóng", "Xám Đá"}
                : new String[]{"Trắng Nguyên Bản", "Titan Tự Nhiên"};
        String[] hexes = lower.contains("ốp") || lower.contains("case")
                ? new String[]{"#283655", "#1E2024", "#8E939C"}
                : new String[]{"#F4F5F7", "#B8B4AC"};
        String[] thumbs = {img0, img1, img2};
        for (int i = 0; i < names.length; i++) {
            list.add(buildColorOption(names[i], hexes[i], thumbs[i % thumbs.length], i == 0));
        }
        return list;
    }

    public String getDefaultStorageLabel() {
        List<Map<String, Object>> opts = getStorageOptions();
        for (Map<String, Object> o : opts) {
            if (Boolean.TRUE.equals(o.get("isDefault"))) return String.valueOf(o.get("label"));
        }
        return opts.isEmpty() ? "" : String.valueOf(opts.get(0).get("label"));
    }

    public String getDefaultColorName() {
        List<Map<String, Object>> opts = getColorOptions();
        for (Map<String, Object> o : opts) {
            if (Boolean.TRUE.equals(o.get("isDefault"))) return String.valueOf(o.get("name"));
        }
        return opts.isEmpty() ? "" : String.valueOf(opts.get(0).get("name"));
    }

    private Map<String, Object> buildStorageOption(String label, long delta, boolean isDefault) {
        Map<String, Object> m = new LinkedHashMap<>();
        BigDecimal price = sellPrice.add(BigDecimal.valueOf(delta)).max(new BigDecimal("100000"));
        m.put("label", label);
        m.put("delta", delta);
        m.put("price", price);
        m.put("isDefault", isDefault);
        return m;
    }

    private Map<String, Object> buildColorOption(String name, String hex, String imgUrl, boolean isDefault) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("hex", hex);
        m.put("imgUrl", imgUrl != null ? imgUrl : "");
        m.put("isDefault", isDefault);
        return m;
    }
}
