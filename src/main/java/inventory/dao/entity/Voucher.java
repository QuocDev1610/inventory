package inventory.dao.entity;

import org.springframework.format.annotation.DateTimeFormat;

import javax.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "voucher", uniqueConstraints = {
        @UniqueConstraint(name = "uk_voucher_code", columnNames = "code")
})
public class Voucher {
    public static final String TYPE_PERCENT = "PERCENT";
    public static final String TYPE_FIXED = "FIXED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Integer id;

    @Column(name = "code", nullable = false, length = 40)
    private String code;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "discount_type", nullable = false, length = 20)
    private String discountType = TYPE_PERCENT;

    @Column(name = "discount_value", nullable = false, precision = 15, scale = 2)
    private BigDecimal discountValue = BigDecimal.ZERO;

    @Column(name = "max_discount", precision = 15, scale = 2)
    private BigDecimal maxDiscount;

    @Column(name = "min_order_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal minOrderAmount = BigDecimal.ZERO;

    @Column(name = "usage_limit", nullable = false)
    private Integer usageLimit = 100;

    @Column(name = "used_count", nullable = false)
    private Integer usedCount = 0;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @Column(name = "start_date")
    private LocalDate startDate;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "active_flag", nullable = false)
    private Integer activeFlag = 1;

    @Column(name = "banner_theme", length = 30)
    private String bannerTheme = "APPLE_BLUE";

    @Column(name = "banner_url", length = 255)
    private String bannerUrl;

    @Column(name = "CREATE_DATE", nullable = false)
    private Instant createDate;

    @Column(name = "UPDATE_DATE", nullable = false)
    private Instant updateDate;

    @Transient
    public boolean isCurrentlyValid(LocalDate today) {
        if (!Integer.valueOf(1).equals(activeFlag)) return false;
        if (today == null) today = LocalDate.now();
        if (startDate != null && today.isBefore(startDate)) return false;
        if (endDate != null && today.isAfter(endDate)) return false;
        int limit = usageLimit != null ? usageLimit : 0;
        int used = usedCount != null ? usedCount : 0;
        return limit <= 0 || used < limit;
    }

    @Transient
    public BigDecimal calculateDiscount(BigDecimal subtotal) {
        if (subtotal == null || subtotal.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal minAmt = minOrderAmount != null ? minOrderAmount : BigDecimal.ZERO;
        if (subtotal.compareTo(minAmt) < 0) {
            return BigDecimal.ZERO;
        }

        BigDecimal discount;
        if (TYPE_PERCENT.equalsIgnoreCase(discountType)) {
            BigDecimal pct = discountValue != null ? discountValue : BigDecimal.ZERO;
            discount = subtotal.multiply(pct).divide(new BigDecimal("100"), 0, RoundingMode.HALF_UP);
            if (maxDiscount != null && maxDiscount.compareTo(BigDecimal.ZERO) > 0 && discount.compareTo(maxDiscount) > 0) {
                discount = maxDiscount;
            }
        } else {
            discount = discountValue != null ? discountValue : BigDecimal.ZERO;
        }

        if (discount.compareTo(subtotal) > 0) {
            return subtotal;
        }
        return discount.max(BigDecimal.ZERO);
    }

    @Transient
    public String getRemainingLabel() {
        return usageLimit == null || usageLimit <= 0 ? "Không giới hạn lượt" : "Còn " + getRemainingCount() + " lượt";
    }

    @Transient
    public int getRemainingCount() {
        int limit = usageLimit != null ? usageLimit : 0;
        int used = usedCount != null ? usedCount : 0;
        return Math.max(0, limit - used);
    }

    private static String compactAmount(BigDecimal amount) {
        if (amount == null) return "0đ";
        if (amount.remainder(BigDecimal.valueOf(1_000_000)).signum() == 0 && amount.signum() > 0) {
            return amount.movePointLeft(6).stripTrailingZeros().toPlainString() + "TR";
        }
        if (amount.signum() > 0 && amount.remainder(BigDecimal.valueOf(1000)).signum() == 0) {
            return amount.movePointLeft(3).stripTrailingZeros().toPlainString() + "K";
        }
        return java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("vi-VN")).format(amount) + "đ";
    }

    @Transient
    public String getShortDiscountBadge() {
        if (TYPE_PERCENT.equalsIgnoreCase(discountType) && discountValue != null) {
            return discountValue.stripTrailingZeros().toPlainString().replace('.', ',') + "%";
        }
        return compactAmount(discountValue);
    }

    @Transient
    public String getDiscountSubLabel() {
        return TYPE_PERCENT.equalsIgnoreCase(discountType) && maxDiscount != null && maxDiscount.signum() > 0
                ? "Tối đa " + compactAmount(maxDiscount) : "Trừ trực tiếp";
    }

    @Transient
    public String getMinOrderShortLabel() {
        return minOrderAmount == null || minOrderAmount.signum() <= 0
                ? "Mọi đơn hàng" : "Đơn từ " + compactAmount(minOrderAmount).replace("TR", " triệu");
    }

    @Transient
    public String getOfferConditions() {
        String terms = getMinOrderShortLabel();
        return TYPE_PERCENT.equalsIgnoreCase(discountType) && maxDiscount != null && maxDiscount.signum() > 0
                ? terms + " · " + getDiscountSubLabel() : terms;
    }

    @Transient
    public int getRemainingPercent() {
        int limit = usageLimit != null ? usageLimit : 0;
        if (limit <= 0) return 100;
        int rem = getRemainingCount();
        return rem == 0 ? 0 : Math.max(1, Math.min(100, (int) Math.round(rem * 100.0 / limit)));
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDiscountType() { return discountType; }
    public void setDiscountType(String discountType) { this.discountType = discountType; }

    public BigDecimal getDiscountValue() { return discountValue; }
    public void setDiscountValue(BigDecimal discountValue) { this.discountValue = discountValue; }

    public BigDecimal getMaxDiscount() { return maxDiscount; }
    public void setMaxDiscount(BigDecimal maxDiscount) { this.maxDiscount = maxDiscount; }

    public BigDecimal getMinOrderAmount() { return minOrderAmount; }
    public void setMinOrderAmount(BigDecimal minOrderAmount) { this.minOrderAmount = minOrderAmount; }

    public Integer getUsageLimit() { return usageLimit; }
    public void setUsageLimit(Integer usageLimit) { this.usageLimit = usageLimit; }

    public Integer getUsedCount() { return usedCount; }
    public void setUsedCount(Integer usedCount) { this.usedCount = usedCount; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

    public Integer getActiveFlag() { return activeFlag; }
    public void setActiveFlag(Integer activeFlag) { this.activeFlag = activeFlag; }

    public Instant getCreateDate() { return createDate; }
    public void setCreateDate(Instant createDate) { this.createDate = createDate; }

    public Instant getUpdateDate() { return updateDate; }
    public void setUpdateDate(Instant updateDate) { this.updateDate = updateDate; }

    public String getBannerTheme() {
        // Existing campaigns keep their codes, dates and quotas.
        if (bannerTheme != null && "EMERALD_TECH".equalsIgnoreCase(bannerTheme.trim())) return "TET_RED_GOLD";
        return (bannerTheme != null && !bannerTheme.trim().isEmpty()) ? bannerTheme.trim() : "APPLE_BLUE";
    }
    public void setBannerTheme(String bannerTheme) { this.bannerTheme = bannerTheme; }

    public String getBannerUrl() { return bannerUrl; }
    public void setBannerUrl(String bannerUrl) { this.bannerUrl = bannerUrl; }

    @Transient
    public String getResolvedBannerUrl() {
        String custom = bannerUrl == null ? "" : bannerUrl.trim();
        if (id == null || id <= 0) return custom;
        if (!custom.isEmpty() && !custom.startsWith("/api/shop/voucher/banner/")
                && !custom.startsWith("/upload/voucher-banners/")) return custom;
        String version = "TET_RED_GOLD".equalsIgnoreCase(getBannerTheme()) ? "tet2-" : "";
        return "/api/shop/voucher/banner/" + id + ".png?v=" + version + (updateDate == null ? 0 : updateDate.getEpochSecond());
    }

    @Transient
    public String getBannerThemeCssClass() {
        String t = getBannerTheme().toUpperCase(java.util.Locale.ROOT);
        if ("CHRISTMAS_RED".equals(t)) return "is-holiday";
        if ("TET_RED_GOLD".equals(t)) return "is-tet";
        if ("MIDNIGHT_GOLD".equals(t)) return "is-midnight";
        if ("TITANIUM_DARK".equals(t)) return "is-titanium";
        return "is-percent";
    }
}
