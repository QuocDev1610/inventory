package inventory.model;

import inventory.dao.entity.ProductInfo;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
        String raw = product != null ? product.getShortSummary() : "";
        return isLikeNewProduct() ? normalizeLikeNewCopy(raw) : raw;
    }

    public List<String[]> getSpecEntries() {
        List<String[]> raw = product != null ? product.getSpecEntries() : List.of();
        if (!isLikeNewProduct()) {
            return raw;
        }
        List<String[]> normalized = new ArrayList<>();
        boolean hasConditionRow = false;
        for (String[] pair : raw) {
            if (pair == null || pair.length < 2) continue;
            String key = pair[0] != null ? pair[0] : "";
            String val = normalizeLikeNewCopy(pair[1]);
            if (key.toLowerCase(Locale.ROOT).contains("tình trạng")) {
                hasConditionRow = true;
                val = LIKE_NEW_STANDARD_COPY;
            }
            normalized.add(new String[]{key, val});
        }
        if (!hasConditionRow) {
            normalized.add(0, new String[]{"Tình trạng máy", LIKE_NEW_STANDARD_COPY});
        }
        return normalized;
    }

    public List<String> getDescriptionParagraphs() {
        List<String> raw = product != null ? product.getDescriptionParagraphs() : List.of();
        if (!isLikeNewProduct()) {
            return raw;
        }
        List<String> normalized = new ArrayList<>(raw.size() + 1);
        for (String para : raw) {
            normalized.add(normalizeLikeNewCopy(para));
        }
        boolean mentionsLikeNew = normalized.stream()
                .anyMatch(s -> s != null && s.toLowerCase(Locale.ROOT).contains("like new"));
        if (!mentionsLikeNew) {
            normalized.add(0, LIKE_NEW_STANDARD_COPY + ".");
        }
        return normalized;
    }

    /**
     * Trả về 3 thông số nổi bật ngắn gọn (Spec Chips) hiển thị ngay trên thẻ sản phẩm trang chủ.
     */
    public List<String> getQuickSpecs() {
        List<String> chips = new ArrayList<>(3);
        String name = product != null && product.getName() != null ? product.getName() : "";
        String lower = name.toLowerCase(Locale.ROOT);
        String catLower = categoryName != null ? categoryName.toLowerCase(Locale.ROOT) : "";

        if (lower.contains("macbook") || catLower.contains("macbook")) {
            chips.add(lower.contains("15") ? "15.3\" Retina" : (lower.contains("14") ? "14.2\" XDR 120Hz" : "13.6\" Retina"));
            chips.add(lower.contains("m4") ? "Apple M4" : "Apple M3");
            chips.add(lower.contains("512") ? "16GB / 512GB" : "16GB / 256GB");
            return chips;
        }
        if (lower.contains("ipad") || catLower.contains("ipad")) {
            chips.add(lower.contains("pro") ? (lower.contains("13") ? "13\" OLED 120Hz" : "11\" OLED 120Hz")
                    : (lower.contains("13") ? "13\" Liquid" : "11\" Liquid"));
            chips.add(lower.contains("m4") ? "Apple M4" : "Apple M2");
            chips.add(lower.contains("512") ? "512GB" : (lower.contains("256") ? "256GB" : "128GB"));
            return chips;
        }
        if (lower.contains("combo")) {
            chips.add("Sạc 20W PD");
            chips.add("Ốp MagSafe");
            chips.add("Tiết kiệm 160K");
            return chips;
        }
        if (lower.contains("sạc") || lower.contains("20w")) {
            chips.add("20W USB-C PD");
            chips.add("50% / 30 phút");
            chips.add("Chính hãng VN/A");
            return chips;
        }
        if (lower.contains("ốp") || lower.contains("magsafe")) {
            chips.add("Silicone MagSafe");
            chips.add("Lót Microfiber");
            chips.add("Camera Control");
            return chips;
        }
        // iPhone family
        if (lower.contains("18 pro max")) {
            chips.add("6.9\" Tandem 120Hz");
            chips.add("A20 Pro 2nm");
            chips.add("512GB · Pin 39h");
        } else if (lower.contains("17 pro max")) {
            chips.add("6.9\" 120Hz");
            chips.add("A19 Pro");
            chips.add("3 Cam 48MP");
        } else if (lower.contains("duo") || lower.contains("fold")) {
            chips.add("7.8\" Gập OLED");
            chips.add("Chip A19 Pro");
            chips.add("Bản lề Titan");
        } else if (lower.contains("17 pro")) {
            chips.add("6.3\" 120Hz");
            chips.add("A19 Pro");
            chips.add("3 Cam 48MP");
        } else if (lower.contains("17 air")) {
            chips.add("Mỏng 5.6mm");
            chips.add("6.6\" 120Hz");
            chips.add("Chip A19");
        } else if (lower.contains("16 pro max")) {
            chips.add("6.9\" 120Hz");
            chips.add("A18 Pro");
            chips.add("Tele 5x · 33h");
        } else if (lower.contains("16 pro")) {
            chips.add("6.3\" 120Hz");
            chips.add("A18 Pro");
            chips.add("Tele 5x");
        } else if (lower.contains("16")) {
            chips.add("6.1\" OLED");
            chips.add("Chip A18");
            chips.add("Camera Control");
        } else if (lower.contains("15 pro max")) {
            chips.add("6.7\" 120Hz");
            chips.add("A17 Pro");
            chips.add("Titan · Tele 5x");
        } else if (lower.contains("15")) {
            chips.add("6.1\" OLED");
            chips.add("A16 Bionic");
            chips.add("Cam 48MP · USB-C");
        } else if (lower.contains("14")) {
            chips.add("6.1\" OLED");
            chips.add("A15 · 6GB RAM");
            chips.add("Action Mode");
        } else if (lower.contains("13")) {
            chips.add("6.1\" OLED");
            chips.add("A15 Bionic");
            chips.add("Pin 19h");
        } else if (lower.contains("iphone 12")) {
            chips.add("6.1\" OLED");
            chips.add("A14 · 5G");
            chips.add("MagSafe");
        } else if (lower.contains("iphone 11")) {
            chips.add("6.1\" Liquid");
            chips.add("A13 Bionic");
            chips.add("Cam kép 12MP");
        } else if (lower.contains("iphone 8")) {
            chips.add("4.7\" Retina");
            chips.add("Chip A11");
            chips.add("Touch ID");
        } else {
            chips.add("Chính hãng VN/A");
            chips.add("Nguyên seal");
            chips.add("BH " + warrantyMonths + " tháng");
        }
        return chips;
    }

    public static final BigDecimal INSTALLMENT_MIN_AMOUNT = new BigDecimal("3000000");

    public boolean isInstallmentEligible() {
        BigDecimal display = isHasFlashDiscount() ? getFlashSaleDisplayPrice() : sellPrice;
        return display != null && display.compareTo(INSTALLMENT_MIN_AMOUNT) >= 0;
    }

    public static final String LIKE_NEW_STANDARD_COPY = "Like New 99% · Zin nguyên bản, pin > 90%, kiểm định 32 bước";
    private static final Pattern IPHONE_NAME_GEN_PATTERN =
            Pattern.compile("\\biphone\\s*(?:(\\d{1,2})|x[rs]?|se)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern IPHONE_SKU_GEN_PATTERN =
            Pattern.compile("^ip0?(\\d{1,2})(?:$|[^0-9])", Pattern.CASE_INSENSITIVE);
    private static final Pattern SEAL_NEW_PHRASE_PATTERN =
            Pattern.compile("(?:hàng\\s+)?(?:mới\\s*100%\\s*(?:nguyên\\s*seal)?|fullbox\\s*nguyên\\s*seal|nguyên\\s*seal\\s*chính\\s*hãng(?:\\s*vn/a)?|nguyên\\s*seal|mới\\s*100%|mới\\s*nguyên\\s*hộp)",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    public boolean isLikeNewProduct() {
        if (product == null) return false;
        String lowerName = product.getName() != null ? product.getName().toLowerCase(Locale.ROOT) : "";
        String lowerCode = product.getCode() != null ? product.getCode().toLowerCase(Locale.ROOT) : "";
        String lowerCat = categoryName != null ? categoryName.toLowerCase(Locale.ROOT) : "";

        // Exclude accessories & non-iPhone Apple families even if name mentions "cho iPhone 16"
        if (lowerCat.contains("phụ kiện") || lowerCat.contains("ipad") || lowerCat.contains("macbook")
                || lowerCat.contains("watch") || lowerCat.contains("airpods")
                || lowerName.contains("ốp") || lowerName.contains("case") || lowerName.contains("sạc")
                || lowerName.contains("cáp") || lowerName.contains("cable") || lowerName.contains("cường lực")
                || lowerName.contains("combo") || lowerName.contains("adapter") || lowerName.contains("charger")
                || lowerName.contains("ipad") || lowerName.contains("macbook") || lowerName.contains("airpods")
                || lowerName.contains("watch") || lowerName.contains("pencil")) {
            return false;
        }

        if (lowerName.contains("like new") || lowerName.contains("máy cũ") || lowerName.contains("cũ đẹp")) {
            return true;
        }

        // Business rule: iPhone 15 and earlier generations are Like New 99%; iPhone 16+ are Brand New 100%
        Matcher nameMatcher = IPHONE_NAME_GEN_PATTERN.matcher(lowerName);
        if (nameMatcher.find()) {
            String genGroup = nameMatcher.group(1);
            if (genGroup == null) {
                return true; // iPhone X / XR / XS / SE
            }
            try {
                int gen = Integer.parseInt(genGroup);
                return gen <= 15;
            } catch (NumberFormatException ignored) {
            }
        }

        if (lowerCode.startsWith("ipx") || lowerCode.startsWith("ipse")) {
            return true;
        }
        Matcher skuMatcher = IPHONE_SKU_GEN_PATTERN.matcher(lowerCode);
        if (skuMatcher.find()) {
            try {
                int gen = Integer.parseInt(skuMatcher.group(1));
                return gen <= 15;
            } catch (NumberFormatException ignored) {
            }
        }
        return false;
    }

    public String getConditionBadgeLabel() {
        return isLikeNewProduct() ? "Like New 99%" : "Mới 100%";
    }

    private String normalizeLikeNewCopy(String text) {
        if (text == null || text.isBlank()) {
            return LIKE_NEW_STANDARD_COPY;
        }
        String replaced = SEAL_NEW_PHRASE_PATTERN.matcher(text).replaceAll(LIKE_NEW_STANDARD_COPY);
        return replaced.replaceAll("\\s{2,}", " ").trim();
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

        if (lower.contains("duo") || lower.contains("fold")) {
            String[] tiers = {"256GB", "512GB", "1TB"};
            long[] offsets = {0L, 4_000_000L, 10_000_000L};
            int defIdx = lower.contains("1tb") ? 2 : (lower.contains("256gb") ? 0 : 1);
            long baseOffset = offsets[defIdx];
            for (int i = 0; i < tiers.length; i++) {
                list.add(buildStorageOption(tiers[i], offsets[i] - baseOffset, i == defIdx));
            }
            return list;
        }

        if (lower.contains("iphone 8") || lower.contains("64gb")) {
            String[] tiers = {"64GB", "128GB", "256GB"};
            long[] offsets = {0L, 1_200_000L, 2_400_000L};
            int defIdx = lower.contains("256gb") ? 2 : (lower.contains("128gb") ? 1 : 0);
            long baseOffset = offsets[defIdx];
            for (int i = 0; i < tiers.length; i++) {
                list.add(buildStorageOption(tiers[i], offsets[i] - baseOffset, i == defIdx));
            }
            return list;
        }

        if (lower.contains("iphone") && (lower.contains("pro") || lower.contains("16") || lower.contains("17") || lower.contains("18"))) {
            boolean isProMax = lower.contains("pro max") || lower.contains("17 air") || lower.contains("17 pro") || lower.contains("18 pro");
            String[] tiers = isProMax
                    ? new String[]{"256GB", "512GB", "1TB"}
                    : new String[]{"128GB", "256GB", "512GB"};
            long[] offsets = isProMax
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

        if (lower.contains("duo") || lower.contains("fold")) {
            String[] names = {"Trắng Ánh Sao", "Titan Đen Vũ Trụ", "Titan Sa Mạc", "Xanh Lưu Ly"};
            String[] hexes = {"#F1EFEA", "#2B2F38", "#D6BEA2", "#7E9AE4"};
            String[] thumbs = {
                "/assets/img/products/iphone-duo-1.jpg",
                "/assets/img/products/iphone-duo-black.jpg",
                "/assets/img/products/iphone-duo-desert.jpg",
                "/assets/img/products/iphone-duo-blue.jpg"
            };
            int defIdx = (lower.contains("đen") || lower.contains("black")) ? 1
                    : ((lower.contains("sa mạc") || lower.contains("desert")) ? 2
                    : ((lower.contains("xanh") || lower.contains("blue")) ? 3 : 0));
            for (int i = 0; i < names.length; i++) {
                list.add(buildColorOption(names[i], hexes[i], i == defIdx ? img0 : thumbs[i], i == defIdx));
            }
            return list;
        }

        if (lower.contains("iphone 18") || lower.contains("iphone 17 pro")) {
            String[] names = {"Titan Đen Vũ Trụ", "Titan Bạc", "Titan Sa Mạc", "Titan Tự Nhiên"};
            String[] hexes = {"#23252A", "#DCE0E5", "#C8B094", "#A9A6A0"};
            String[] thumbs = {
                "/assets/img/products/iphone-18-pro-max-1.jpg",
                "/assets/img/products/iphone-17-pro-max-1.jpg",
                "/assets/img/products/iphone-16-pro-max-1.jpg",
                "/assets/img/products/iphone-16-pro-1.jpg"
            };
            int defIdx = lower.contains("bạc") ? 1 : (lower.contains("sa mạc") ? 2 : (lower.contains("tự nhiên") ? 3 : 0));
            for (int i = 0; i < names.length; i++) {
                list.add(buildColorOption(names[i], hexes[i], i == defIdx ? img0 : thumbs[i], i == defIdx));
            }
            return list;
        }

        if (lower.contains("iphone") && lower.contains("pro")) {
            String[] names = {"Titan Sa Mạc", "Titan Tự Nhiên", "Titan Xanh", "Titan Trắng"};
            String[] hexes = {"#C8B094", "#A9A6A0", "#384B63", "#EAEAE6"};
            String[] thumbs = {
                "/assets/img/products/iphone-16-pro-max-1.jpg",
                "/assets/img/products/iphone-16-pro-1.jpg",
                "/assets/img/products/iphone-15-pro-max-1.jpg",
                img1.isEmpty() ? "/assets/img/products/iphone-16-pro-max-2.jpg" : img1
            };
            int defIdx = lower.contains("tự nhiên") ? 1 : (lower.contains("xanh") ? 2 : (lower.contains("trắng") ? 3 : 0));
            for (int i = 0; i < names.length; i++) {
                list.add(buildColorOption(names[i], hexes[i], i == defIdx ? img0 : thumbs[i], i == defIdx));
            }
            return list;
        }

        if (lower.contains("iphone 8")) {
            String[] names = {"Vàng Gold", "Bạc Silver", "Xám Không Gian"};
            String[] hexes = {"#E8D0BA", "#E3E5E8", "#4A4D52"};
            String[] thumbs = {img0, img1, img3};
            for (int i = 0; i < names.length; i++) {
                list.add(buildColorOption(names[i], hexes[i], thumbs[i], i == 0));
            }
            return list;
        }

        if (lower.contains("iphone") || catLower.contains("iphone")) {
            String[] names = {"Xanh Lưu Ly", "Hồng Pastel", "Ánh Sao", "Đêm Xanh Thẳm", "Tím Pastel"};
            String[] hexes = {"#5E7BE8", "#F3C3D8", "#F2EFEA", "#222938", "#B497D6"};
            String[] thumbs = {
                "/assets/img/products/iphone-16-blue-1.jpg",
                "/assets/img/products/iphone-15-pink-1.jpg",
                "/assets/img/products/iphone-14-1.jpg",
                "/assets/img/products/iphone-13-1.jpg",
                "/assets/img/products/iphone-11-1.jpg"
            };
            int defIdx = lower.contains("hồng") ? 1
                    : (lower.contains("ánh sao") || lower.contains("trắng") ? 2
                    : (lower.contains("đêm") || lower.contains("đen") ? 3
                    : (lower.contains("tím") ? 4 : 0)));
            // Keep 4 crisp options centered on this model's signature palette
            int[] order = (defIdx == 4) ? new int[]{4, 0, 2, 3} : new int[]{0, 1, 2, 3};
            for (int idx : order) {
                list.add(buildColorOption(names[idx], hexes[idx], idx == defIdx ? img0 : thumbs[idx], idx == defIdx));
            }
            return list;
        }

        if (lower.contains("macbook") || catLower.contains("macbook")) {
            String[] names = {"Đêm Xanh Thẳm", "Ánh Sao", "Đen Không Gian", "Bạc Silver"};
            String[] hexes = {"#26303F", "#E6DEC8", "#202226", "#D8DCE2"};
            String[] thumbs = {
                "/assets/img/products/macbook-air-m3-1.jpg",
                "/assets/img/products/macbook-air-m3-15-1.jpg",
                "/assets/img/products/macbook-pro-m4-1.jpg",
                img1
            };
            int defIdx = lower.contains("ánh sao") || lower.contains("starlight") ? 1
                    : (lower.contains("đen không gian") || lower.contains("pro") ? 2
                    : (lower.contains("bạc") || lower.contains("silver") ? 3 : 0));
            for (int i = 0; i < names.length; i++) {
                list.add(buildColorOption(names[i], hexes[i], i == defIdx ? img0 : thumbs[i], i == defIdx));
            }
            return list;
        }

        if (lower.contains("ipad") || catLower.contains("ipad")) {
            String[] names = {"Đen Không Gian", "Ánh Sao", "Bạc Silver"};
            String[] hexes = {"#26272B", "#E5DCCB", "#D9DDE3"};
            String[] thumbs = {
                "/assets/img/products/ipad-pro-m4-1.jpg",
                "/assets/img/products/ipad-air-m2-1.jpg",
                "/assets/img/products/ipad-pro-m4-13-1.jpg"
            };
            int defIdx = lower.contains("air") || lower.contains("ánh sao") ? 1 : (lower.contains("bạc") ? 2 : 0);
            for (int i = 0; i < names.length; i++) {
                list.add(buildColorOption(names[i], hexes[i], i == defIdx ? img0 : thumbs[i], i == defIdx));
            }
            return list;
        }

        // Accessories / Combo
        String[] names = lower.contains("ốp") || lower.contains("case")
                ? new String[]{"Xanh Đêm", "Đen Bóng", "Xám Đá"}
                : new String[]{"Trắng Nguyên Bản", "Bản Chính Hãng VN/A"};
        String[] hexes = lower.contains("ốp") || lower.contains("case")
                ? new String[]{"#283655", "#1E2024", "#8E939C"}
                : new String[]{"#F4F5F7", "#D8DCE2"};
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

    public String getTransparentImgUrl() {
        return toCutoutUrl(product != null ? product.getImgUrl() : null);
    }

    public String getTransparentSecondaryImgUrl() {
        String sec = getSecondaryImgUrl();
        if (sec == null || sec.isEmpty()) return "";
        return toCutoutUrl(sec);
    }

    private String toCutoutUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return "";
        String trimmed = rawUrl.trim();
        if (trimmed.startsWith("/assets/img/products/") && (trimmed.endsWith("-1.jpg") || trimmed.endsWith("-2.jpg"))) {
            String file = trimmed.substring("/assets/img/products/".length());
            String png = file.substring(0, file.length() - 4) + ".png";
            return "/assets/img/cutouts/" + png;
        }
        return trimmed;
    }

    public String getModel3dUrl() {
        String code = product != null && product.getCode() != null
                ? product.getCode().trim().toUpperCase(Locale.ROOT)
                : "";
        String name = product != null && product.getName() != null
                ? product.getName().toLowerCase(Locale.ROOT)
                : "";
        String cat = categoryName != null ? categoryName.toLowerCase(Locale.ROOT) : "";
        if (code.startsWith("MB") || name.contains("macbook") || cat.contains("macbook")) {
            return "/assets/models/macbook-pro.glb?v=2";
        }
        if (code.startsWith("IPAD") || name.contains("ipad") || cat.contains("ipad")) {
            return "/assets/models/ipad-pro.glb";
        }
        if (code.startsWith("IPDUO") || name.contains("duo") || name.contains("fold")) {
            return "/assets/models/iphone-3d.glb";
        }
        if ((code.startsWith("IP") && !code.startsWith("IPAD"))
                || (name.contains("iphone") && !cat.contains("phụ kiện"))
                || cat.contains("iphone")) {
            return "/assets/models/iphone-18-pro-max.glb";
        }
        return "";
    }

    public String getHeroCutoutImgUrl() {
        String code = product != null && product.getCode() != null
                ? product.getCode().trim().toUpperCase(Locale.ROOT)
                : "";
        String name = product != null && product.getName() != null
                ? product.getName().toLowerCase(Locale.ROOT)
                : "";
        if (code.startsWith("MBP-M4") || name.contains("macbook pro m4")) {
            return "/assets/img/hero/hero-stage-mbp-m4.png?v=70";
        }
        if (code.startsWith("IPDUO") || name.contains("duo") || name.contains("fold")) {
            return "/assets/img/hero/hero-stage-iphone-duo.png?v=70";
        }
        if (code.startsWith("IP16PM") || name.contains("iphone 16 pro max")) {
            return "/assets/img/hero/hero-3d-ip16pm.jpg";
        }
        if (code.startsWith("IPAD-PRO-M4") || name.contains("ipad pro m4")) {
            return "/assets/img/hero/hero-stage-ipad-pro-m4.png?v=70";
        }
        if (code.startsWith("IP17PM") || name.contains("iphone 17 pro max")) {
            return "/assets/img/hero/hero-stage-ip17pm.png?v=70";
        }
        return product != null && product.getImgUrl() != null ? product.getImgUrl() : "";
    }

    public String getHeroDisplayLabel() {
        String raw = product != null && product.getName() != null ? product.getName().trim() : "";
        if (raw.isEmpty()) return "";
        if (raw.contains("Duo Fold ")) {
            return raw.replaceFirst("Duo Fold\\s+", "Duo Fold \u00B7 ");
        }
        if (raw.contains("14 inch ")) {
            return raw.replaceFirst("14 inch\\s+", "14 inch \u00B7 ");
        }
        if (raw.contains("13 inch ")) {
            return raw.replaceFirst("13 inch\\s+", "13 inch \u00B7 ");
        }
        if (raw.contains("Pro Max ")) {
            return raw.replaceFirst("Pro Max\\s+", "Pro Max \u00B7 ");
        }
        return raw;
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
