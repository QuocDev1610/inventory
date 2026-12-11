package inventory.service;

import inventory.dao.SalesOrderDAO;
import inventory.dao.entity.SalesOrder;
import inventory.utils.constant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Chương trình Thành viên & Tích điểm VIP (phong cách Smember / Quà Tặng VIP):
 * - Tự động phân hạng theo tổng chi tiêu từ các đơn hàng đã hoàn thành hoặc đã thanh toán.
 * - Tự động tích lũy 1% điểm thưởng (1 điểm = 1.000₫, mỗi 100.000₫ chi tiêu nhận 1 điểm).
 * - Tự động giảm thêm 1% - 3% theo hạng thành viên & cho phép trừ điểm thưởng trực tiếp khi thanh toán.
 */
@Service
public class MemberLoyaltyService {

    public static final BigDecimal SILVER_THRESHOLD = new BigDecimal("15000000");
    public static final BigDecimal GOLD_THRESHOLD = new BigDecimal("40000000");
    public static final BigDecimal DIAMOND_THRESHOLD = new BigDecimal("80000000");

    public static final BigDecimal POINT_VALUE_VND = new BigDecimal("1000");
    public static final BigDecimal SPEND_PER_POINT_VND = new BigDecimal("100000"); // 1% cashback

    private final SalesOrderDAO salesOrderDAO;

    public MemberLoyaltyService(SalesOrderDAO salesOrderDAO) {
        this.salesOrderDAO = salesOrderDAO;
    }

    public static class MemberLoyaltyProfile {
        private final Integer userId;
        private final String memberCode;
        private final String tierKey;
        private final String tierName;
        private final String tierIcon;
        private final int discountPercent;
        private final BigDecimal maxTierDiscount;
        private final BigDecimal qualifyingSpend;
        private final int qualifyingOrders;
        private final int earnedPoints;
        private final int pendingPoints;
        private final int redeemedPoints;
        private final int availablePoints;
        private final BigDecimal availablePointsValue;
        private final String nextTierName;
        private final BigDecimal amountToNextTier;
        private final int progressPercent;

        public MemberLoyaltyProfile(Integer userId,
                                    String memberCode,
                                    String tierKey,
                                    String tierName,
                                    String tierIcon,
                                    int discountPercent,
                                    BigDecimal maxTierDiscount,
                                    BigDecimal qualifyingSpend,
                                    int qualifyingOrders,
                                    int earnedPoints,
                                    int pendingPoints,
                                    int redeemedPoints,
                                    int availablePoints,
                                    BigDecimal availablePointsValue,
                                    String nextTierName,
                                    BigDecimal amountToNextTier,
                                    int progressPercent) {
            this.userId = userId;
            this.memberCode = memberCode;
            this.tierKey = tierKey;
            this.tierName = tierName;
            this.tierIcon = tierIcon;
            this.discountPercent = discountPercent;
            this.maxTierDiscount = maxTierDiscount;
            this.qualifyingSpend = qualifyingSpend;
            this.qualifyingOrders = qualifyingOrders;
            this.earnedPoints = earnedPoints;
            this.pendingPoints = pendingPoints;
            this.redeemedPoints = redeemedPoints;
            this.availablePoints = availablePoints;
            this.availablePointsValue = availablePointsValue;
            this.nextTierName = nextTierName;
            this.amountToNextTier = amountToNextTier;
            this.progressPercent = progressPercent;
        }

        public Integer getUserId() { return userId; }
        public String getMemberCode() { return memberCode; }
        public String getTierKey() { return tierKey; }
        public String getTierName() { return tierName; }
        public String getTierIcon() { return tierIcon; }
        public int getDiscountPercent() { return discountPercent; }
        public BigDecimal getMaxTierDiscount() { return maxTierDiscount; }
        public BigDecimal getQualifyingSpend() { return qualifyingSpend; }
        public int getQualifyingOrders() { return qualifyingOrders; }
        public int getEarnedPoints() { return earnedPoints; }
        public int getPendingPoints() { return pendingPoints; }
        public int getRedeemedPoints() { return redeemedPoints; }
        public int getAvailablePoints() { return availablePoints; }
        public BigDecimal getAvailablePointsValue() { return availablePointsValue; }
        public String getNextTierName() { return nextTierName; }
        public BigDecimal getAmountToNextTier() { return amountToNextTier; }
        public int getProgressPercent() { return progressPercent; }
        public boolean isHighestTier() { return "diamond".equals(tierKey); }
        public boolean isHasTierDiscount() { return discountPercent > 0; }

        /**
         * Tỷ lệ hiển thị khớp trực quan với thanh 4 mốc đều nhau: Mới (0%) - Bạc (33%) - Vàng (67%) - Kim Cương (100%).
         */
        public int getJourneyBarPercent() {
            if ("diamond".equals(tierKey)) return 100;
            if ("gold".equals(tierKey)) return Math.min(100, 67 + (int) Math.round(progressPercent * 0.33));
            if ("silver".equals(tierKey)) return Math.min(67, 33 + (int) Math.round(progressPercent * 0.34));
            return Math.min(33, (int) Math.round(progressPercent * 0.33));
        }
    }

    public static class PointsRedemptionPreview {
        private final int pointsUsed;
        private final BigDecimal discountAmount;

        public PointsRedemptionPreview(int pointsUsed, BigDecimal discountAmount) {
            this.pointsUsed = pointsUsed;
            this.discountAmount = discountAmount;
        }

        public int getPointsUsed() { return pointsUsed; }
        public BigDecimal getDiscountAmount() { return discountAmount; }
    }

    @Transactional(readOnly = true)
    public MemberLoyaltyProfile getProfile(Integer userId) {
        if (userId == null || userId <= 0 || salesOrderDAO == null) {
            return buildProfile(userId, List.of());
        }
        List<SalesOrder> orders = salesOrderDAO.findByProperty("customer.id", userId);
        return buildProfile(userId, orders);
    }

    public MemberLoyaltyProfile buildProfile(Integer userId, List<SalesOrder> orders) {
        BigDecimal spend = BigDecimal.ZERO;
        BigDecimal pendingSpend = BigDecimal.ZERO;
        int qualifyingOrders = 0;
        int redeemedPoints = 0;

        if (orders != null) {
            for (SalesOrder o : orders) {
                if (o == null || constant.ORDER_CANCELLED.equals(o.getStatus())) {
                    continue;
                }
                redeemedPoints += o.getEffectivePointsRedeemed();
                // Chuẩn nghiệp vụ bán lẻ: chỉ cộng điểm thưởng & xét hạng khi đơn thực sự HOÀN THÀNH
                if (constant.ORDER_COMPLETED.equals(o.getStatus())) {
                    if (o.getTotalAmount() != null && o.getTotalAmount().signum() > 0) {
                        spend = spend.add(o.getTotalAmount());
                    }
                    qualifyingOrders++;
                } else if (o.getTotalAmount() != null && o.getTotalAmount().signum() > 0) {
                    pendingSpend = pendingSpend.add(o.getTotalAmount());
                }
            }
        }

        int earnedPoints = spend.divide(SPEND_PER_POINT_VND, 0, RoundingMode.DOWN).intValue();
        int pendingPoints = pendingSpend.divide(SPEND_PER_POINT_VND, 0, RoundingMode.DOWN).intValue();
        int availablePoints = Math.max(0, earnedPoints - redeemedPoints);
        BigDecimal availableValue = BigDecimal.valueOf(availablePoints).multiply(POINT_VALUE_VND);

        String tierKey;
        String tierName;
        String tierIcon;
        int discountPercent;
        BigDecimal maxTierDiscount;
        String nextTierName;
        BigDecimal amountToNext;
        int progressPct;

        if (spend.compareTo(DIAMOND_THRESHOLD) >= 0) {
            tierKey = "diamond";
            tierName = "Hạng Kim Cương";
            tierIcon = "💎";
            discountPercent = 3;
            maxTierDiscount = new BigDecimal("2000000");
            nextTierName = "";
            amountToNext = BigDecimal.ZERO;
            progressPct = 100;
        } else if (spend.compareTo(GOLD_THRESHOLD) >= 0) {
            tierKey = "gold";
            tierName = "Hạng Vàng";
            tierIcon = "👑";
            discountPercent = 2;
            maxTierDiscount = new BigDecimal("1000000");
            nextTierName = "Hạng Kim Cương";
            amountToNext = DIAMOND_THRESHOLD.subtract(spend).max(BigDecimal.ZERO);
            progressPct = computeRangeProgress(spend, GOLD_THRESHOLD, DIAMOND_THRESHOLD);
        } else if (spend.compareTo(SILVER_THRESHOLD) >= 0) {
            tierKey = "silver";
            tierName = "Hạng Bạc";
            tierIcon = "🥈";
            discountPercent = 1;
            maxTierDiscount = new BigDecimal("500000");
            nextTierName = "Hạng Vàng";
            amountToNext = GOLD_THRESHOLD.subtract(spend).max(BigDecimal.ZERO);
            progressPct = computeRangeProgress(spend, SILVER_THRESHOLD, GOLD_THRESHOLD);
        } else {
            tierKey = "new";
            tierName = "Thành viên Mới";
            tierIcon = "⭐";
            discountPercent = 0;
            maxTierDiscount = BigDecimal.ZERO;
            nextTierName = "Hạng Bạc";
            amountToNext = SILVER_THRESHOLD.subtract(spend).max(BigDecimal.ZERO);
            progressPct = computeRangeProgress(spend, BigDecimal.ZERO, SILVER_THRESHOLD);
        }

        int safeId = userId != null && userId > 0 ? userId : 0;
        String memberCode = String.format("IP-VIP-%04d", safeId);

        return new MemberLoyaltyProfile(
                userId,
                memberCode,
                tierKey,
                tierName,
                tierIcon,
                discountPercent,
                maxTierDiscount,
                spend,
                qualifyingOrders,
                earnedPoints,
                pendingPoints,
                redeemedPoints,
                availablePoints,
                availableValue,
                nextTierName,
                amountToNext,
                progressPct
        );
    }

    public BigDecimal calculateTierDiscount(MemberLoyaltyProfile profile, BigDecimal baseAmount) {
        if (profile == null || profile.getDiscountPercent() <= 0 || baseAmount == null || baseAmount.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal raw = baseAmount
                .multiply(BigDecimal.valueOf(profile.getDiscountPercent()))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN);
        // Làm tròn xuống hàng nghìn cho số tiền đẹp mắt
        BigDecimal rounded = raw.divide(POINT_VALUE_VND, 0, RoundingMode.DOWN).multiply(POINT_VALUE_VND);
        if (profile.getMaxTierDiscount() != null && profile.getMaxTierDiscount().signum() > 0) {
            rounded = rounded.min(profile.getMaxTierDiscount());
        }
        return rounded.min(baseAmount).max(BigDecimal.ZERO);
    }

    /**
     * Tính số điểm thưởng tối đa được phép trừ cho 1 đơn hàng (tối đa 15% giá trị tạm tính & không vượt tổng còn lại).
     */
    public PointsRedemptionPreview calculatePointsRedemption(MemberLoyaltyProfile profile,
                                                             BigDecimal subtotal,
                                                             BigDecimal remainingAfterOtherDiscounts) {
        if (profile == null || profile.getAvailablePoints() <= 0
                || subtotal == null || subtotal.signum() <= 0
                || remainingAfterOtherDiscounts == null || remainingAfterOtherDiscounts.signum() <= 0) {
            return new PointsRedemptionPreview(0, BigDecimal.ZERO);
        }
        BigDecimal capByPercent = subtotal.multiply(new BigDecimal("15"))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN);
        BigDecimal maxVnd = capByPercent.min(remainingAfterOtherDiscounts);
        int maxPointsByOrder = maxVnd.divide(POINT_VALUE_VND, 0, RoundingMode.DOWN).intValue();
        int pointsToUse = Math.min(profile.getAvailablePoints(), Math.max(0, maxPointsByOrder));
        BigDecimal discount = BigDecimal.valueOf(pointsToUse).multiply(POINT_VALUE_VND);
        return new PointsRedemptionPreview(pointsToUse, discount);
    }

    public int estimateEarnedPoints(BigDecimal orderTotal) {
        if (orderTotal == null || orderTotal.signum() <= 0) {
            return 0;
        }
        return orderTotal.divide(SPEND_PER_POINT_VND, 0, RoundingMode.DOWN).intValue();
    }

    private int computeRangeProgress(BigDecimal value, BigDecimal min, BigDecimal max) {
        BigDecimal span = max.subtract(min);
        if (span.signum() <= 0) return 100;
        BigDecimal done = value.subtract(min).max(BigDecimal.ZERO);
        int pct = done.multiply(BigDecimal.valueOf(100)).divide(span, 0, RoundingMode.DOWN).intValue();
        return Math.max(0, Math.min(100, pct));
    }
}
