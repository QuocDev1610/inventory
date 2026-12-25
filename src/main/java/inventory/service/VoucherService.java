package inventory.service;

import inventory.dao.SalesOrderDAO;
import inventory.dao.VoucherDAO;
import inventory.dao.entity.Voucher;
import inventory.model.paging;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
@Transactional
public class VoucherService {
    private static final Logger log = LoggerFactory.getLogger(VoucherService.class);
    private final VoucherDAO voucherDAO;
    private final VoucherBannerGeneratorService bannerGenerator;
    private SalesOrderDAO salesOrderDAO;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSalesOrderDAO(SalesOrderDAO salesOrderDAO) {
        this.salesOrderDAO = salesOrderDAO;
    }

    @Value("${app.catalog.cache-ttl-ms:0}")
    private long cacheTtlMs = 0L;

    private final Object publicVoucherLock = new Object();
    private volatile List<Voucher> cachedPublicVouchers;
    private volatile long cachedPublicVouchersAtMs;

    public void evictCache() {
        cachedPublicVouchers = null;
        cachedPublicVouchersAtMs = 0L;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public VoucherService(VoucherDAO voucherDAO, VoucherBannerGeneratorService bannerGenerator) {
        this.voucherDAO = voucherDAO;
        this.bannerGenerator = bannerGenerator;
    }

    public VoucherService(VoucherDAO voucherDAO) {
        this(voucherDAO, null);
    }

    public static class VoucherValidationResult {
        private final boolean valid;
        private final String message;
        private final Voucher voucher;
        private final BigDecimal discountAmount;

        public VoucherValidationResult(boolean valid, String message, Voucher voucher, BigDecimal discountAmount) {
            this.valid = valid;
            this.message = message;
            this.voucher = voucher;
            this.discountAmount = discountAmount != null ? discountAmount : BigDecimal.ZERO;
        }

        public boolean isValid() { return valid; }
        public String getMessage() { return message; }
        public Voucher getVoucher() { return voucher; }
        public BigDecimal getDiscountAmount() { return discountAmount; }
    }

    @Transactional(readOnly = true)
    public List<Voucher> findAllAdmin(String keyword, paging paging) {
        StringBuilder q = new StringBuilder();
        Map<String, Object> params = new HashMap<>();
        if (keyword != null && !keyword.isBlank()) {
            q.append(" and (upper(model.code) like :kw or lower(model.name) like :kwLower)");
            params.put("kw", "%" + keyword.trim().toUpperCase() + "%");
            params.put("kwLower", "%" + keyword.trim().toLowerCase() + "%");
        }
        q.append(" order by model.activeFlag desc, model.createDate desc");
        return voucherDAO.findAllIncludingInactive(q.toString(), params, paging);
    }

    @Transactional(propagation = Propagation.SUPPORTS)
    public List<Voucher> findActivePublicVouchers() {
        long now = System.currentTimeMillis();
        if (cacheTtlMs > 0) {
            List<Voucher> snap = cachedPublicVouchers;
            if (snap != null && (now - cachedPublicVouchersAtMs) < cacheTtlMs) {
                return snap;
            }
            synchronized (publicVoucherLock) {
                now = System.currentTimeMillis();
                snap = cachedPublicVouchers;
                if (snap != null && (now - cachedPublicVouchersAtMs) < cacheTtlMs) {
                    return snap;
                }
                List<Voucher> loaded = loadActivePublicVouchers();
                cachedPublicVouchers = loaded;
                cachedPublicVouchersAtMs = System.currentTimeMillis();
                return loaded;
            }
        }
        return loadActivePublicVouchers();
    }

    private List<Voucher> loadActivePublicVouchers() {
        List<Voucher> all = voucherDAO.findAll(" order by model.discountValue desc", null, null);
        LocalDate today = LocalDate.now();
        List<Voucher> valid = new ArrayList<>();
        if (all != null) {
            for (Voucher v : all) {
                if (v.isCurrentlyValid(today)) {
                    valid.add(v);
                }
            }
        }
        return Collections.unmodifiableList(valid);
    }

    @Transactional(readOnly = true)
    public Voucher findById(int id) {
        return voucherDAO.findById(Voucher.class, id);
    }

    @Transactional(readOnly = true)
    public Voucher findByCode(String code) {
        List<Voucher> list = voucherDAO.findByCodeIgnoreCase(code);
        return list.isEmpty() ? null : list.get(0);
    }

    public boolean isSingleUseNewCustomerVoucher(Voucher v) {
        if (v == null) return false;
        String code = v.getCode() != null ? v.getCode().trim().toUpperCase(Locale.ROOT) : "";
        String name = v.getName() != null ? v.getName().toLowerCase(Locale.ROOT) : "";
        return code.startsWith("WELCOME")
                || code.startsWith("NEW")
                || code.startsWith("FIRST")
                || code.contains("KHACHMOI")
                || name.contains("khách mới")
                || name.contains("chào mừng")
                || name.contains("đơn đầu tiên");
    }

    @Transactional(readOnly = true)
    public VoucherValidationResult validateForOrder(String code, BigDecimal subtotal) {
        return validateForOrder(code, subtotal, null, null);
    }

    @Transactional(readOnly = true)
    public VoucherValidationResult validateForOrder(String code, BigDecimal subtotal, Integer userId, String receiverPhone) {
        if (code == null || code.isBlank()) {
            return new VoucherValidationResult(false, "Vui lòng nhập mã giảm giá.", null, BigDecimal.ZERO);
        }
        return validateVoucher(findByCode(code), subtotal, userId, receiverPhone);
    }

    @Transactional(readOnly = true)
    public VoucherValidationResult bestForCart(BigDecimal subtotal, Integer userId, String phone) {
        VoucherValidationResult best = new VoucherValidationResult(false,
                "Chưa có mã ưu đãi phù hợp với giỏ hàng này.", null, BigDecimal.ZERO);
        for (Voucher voucher : findActivePublicVouchers()) {
            VoucherValidationResult candidate = validateVoucher(voucher, subtotal, userId, phone);
            if (candidate.isValid() && candidate.getDiscountAmount().compareTo(best.getDiscountAmount()) > 0) {
                best = candidate;
            }
        }
        return best;
    }

    private VoucherValidationResult validateVoucher(Voucher v, BigDecimal subtotal, Integer userId, String receiverPhone) {
        if (v == null || !Integer.valueOf(1).equals(v.getActiveFlag())) {
            return new VoucherValidationResult(false, "Mã giảm giá không tồn tại hoặc đã bị vô hiệu hóa.", null, BigDecimal.ZERO);
        }

        if (salesOrderDAO != null && isSingleUseNewCustomerVoucher(v)
                && ((userId != null && userId > 0) || (receiverPhone != null && !receiverPhone.isBlank()))) {
            if (salesOrderDAO.hasCustomerUsedVoucher(userId, receiverPhone, v.getCode())) {
                return new VoucherValidationResult(
                        false,
                        "Mã ưu đãi khách mới " + v.getCode() + " chỉ được sử dụng tối đa 1 lần cho mỗi tài khoản / số điện thoại.",
                        v,
                        BigDecimal.ZERO
                );
            }
        }

        LocalDate today = LocalDate.now();
        if (v.getStartDate() != null && today.isBefore(v.getStartDate())) {
            return new VoucherValidationResult(false, "Mã giảm giá chưa đến thời gian áp dụng.", v, BigDecimal.ZERO);
        }
        if (v.getEndDate() != null && today.isAfter(v.getEndDate())) {
            return new VoucherValidationResult(false, "Mã giảm giá đã hết hạn sử dụng.", v, BigDecimal.ZERO);
        }
        int limit = v.getUsageLimit() != null ? v.getUsageLimit() : 0;
        int used = v.getUsedCount() != null ? v.getUsedCount() : 0;
        if (limit > 0 && used >= limit) {
            return new VoucherValidationResult(false, "Mã giảm giá đã hết lượt sử dụng.", v, BigDecimal.ZERO);
        }

        BigDecimal safeSubtotal = subtotal != null ? subtotal : BigDecimal.ZERO;
        BigDecimal minOrder = v.getMinOrderAmount() != null ? v.getMinOrderAmount() : BigDecimal.ZERO;
        if (safeSubtotal.compareTo(minOrder) < 0) {
            String formattedMin = String.format(java.util.Locale.US, "%,.0f", minOrder).replace(',', '.');
            return new VoucherValidationResult(false,
                    "Đơn hàng cần tối thiểu " + formattedMin + " ₫ để áp dụng mã này.",
                    v, BigDecimal.ZERO);
        }

        BigDecimal discount = v.calculateDiscount(safeSubtotal);
        if (discount.compareTo(BigDecimal.ZERO) <= 0) {
            return new VoucherValidationResult(false, "Mã giảm giá không áp dụng được cho giỏ hàng này.", v, BigDecimal.ZERO);
        }
        return new VoucherValidationResult(true, "Áp dụng mã " + v.getCode() + " thành công!", v, discount);
    }

    public void saveOrUpdate(Voucher form) {
        if (form.getCode() == null || form.getCode().isBlank()) {
            throw new IllegalArgumentException("Mã giảm giá không được để trống.");
        }
        if (form.getName() == null || form.getName().isBlank()) {
            throw new IllegalArgumentException("Tên chương trình không được để trống.");
        }

        String normalizedCode = form.getCode().trim().replaceAll("\\s+", "").toUpperCase();
        if (normalizedCode.isEmpty()) {
            throw new IllegalArgumentException("Mã giảm giá không hợp lệ.");
        }
        String type = Voucher.TYPE_FIXED.equalsIgnoreCase(form.getDiscountType())
                ? Voucher.TYPE_FIXED : Voucher.TYPE_PERCENT;

        BigDecimal value = form.getDiscountValue() != null ? form.getDiscountValue() : BigDecimal.ZERO;
        if (value.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Giá trị giảm phải lớn hơn 0.");
        }
        if (Voucher.TYPE_PERCENT.equals(type) && value.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException("Phần trăm giảm không được vượt quá 100%.");
        }
        if (Voucher.TYPE_PERCENT.equals(type) && form.getMaxDiscount() != null && form.getMaxDiscount().signum() < 0) {
            throw new IllegalArgumentException("Mức giảm tối đa không được âm.");
        }
        BigDecimal normalizedMaxDiscount = (Voucher.TYPE_PERCENT.equals(type)
                && form.getMaxDiscount() != null && form.getMaxDiscount().signum() > 0)
                ? form.getMaxDiscount() : null;
        if (form.getStartDate() != null && form.getEndDate() != null && form.getEndDate().isBefore(form.getStartDate())) {
            throw new IllegalArgumentException("Ngày kết thúc phải sau hoặc bằng ngày bắt đầu.");
        }

        Voucher duplicate = findByCode(normalizedCode);
        if (duplicate != null && (form.getId() == null || !duplicate.getId().equals(form.getId()))) {
            throw new IllegalArgumentException("Mã giảm giá '" + normalizedCode + "' đã tồn tại.");
        }

        Instant now = Instant.now();
        if (form.getId() != null && form.getId() > 0) {
            Voucher existing = voucherDAO.findById(Voucher.class, form.getId());
            if (existing == null) {
                throw new IllegalArgumentException("Không tìm thấy mã giảm giá cần cập nhật.");
            }
            existing.setCode(normalizedCode);
            existing.setName(form.getName().trim());
            existing.setDiscountType(type);
            existing.setDiscountValue(value);
            existing.setMaxDiscount(normalizedMaxDiscount);
            existing.setMinOrderAmount(form.getMinOrderAmount() != null && form.getMinOrderAmount().signum() >= 0
                    ? form.getMinOrderAmount() : BigDecimal.ZERO);
            existing.setUsageLimit(form.getUsageLimit() != null && form.getUsageLimit() >= 0
                    ? form.getUsageLimit() : 100);
            existing.setStartDate(form.getStartDate());
            existing.setEndDate(form.getEndDate());
            existing.setBannerTheme(normalizeTheme(form.getBannerTheme(), type));
            if (form.getActiveFlag() != null) {
                existing.setActiveFlag(form.getActiveFlag() == 1 ? 1 : 0);
            }
            existing.setUpdateDate(now);
            if (bannerGenerator != null) {
                existing.setBannerUrl(bannerGenerator.generateAndStoreBanner(existing));
            }
            voucherDAO.update(existing);
            log.info("Updated voucher code={} theme={}", existing.getCode(), existing.getBannerTheme());
        } else {
            form.setCode(normalizedCode);
            form.setName(form.getName().trim());
            form.setDiscountType(type);
            form.setDiscountValue(value);
            form.setMaxDiscount(normalizedMaxDiscount);
            if (form.getMinOrderAmount() == null || form.getMinOrderAmount().signum() < 0) {
                form.setMinOrderAmount(BigDecimal.ZERO);
            }
            if (form.getUsageLimit() == null || form.getUsageLimit() < 0) {
                form.setUsageLimit(100);
            }
            form.setBannerTheme(normalizeTheme(form.getBannerTheme(), type));
            form.setUsedCount(0);
            form.setActiveFlag(1);
            form.setCreateDate(now);
            form.setUpdateDate(now);
            voucherDAO.save(form);
            if (bannerGenerator != null) {
                form.setBannerUrl(bannerGenerator.generateAndStoreBanner(form));
                voucherDAO.update(form);
            }
            log.info("Created voucher code={} theme={}", form.getCode(), form.getBannerTheme());
        }
        evictCache();
    }

    public int regenerateAllBanners(boolean onlyMissing) {
        if (bannerGenerator == null) return 0;
        List<Voucher> all = voucherDAO.findAllIncludingInactive("", null, null);
        if (all == null) return 0;
        int count = 0;
        for (Voucher v : all) {
            if (v == null) continue;
            if (onlyMissing && v.getBannerUrl() != null && !v.getBannerUrl().isBlank()) {
                continue;
            }
            if (v.getBannerTheme() == null || v.getBannerTheme().isBlank() || "APPLE_BLUE".equals(v.getBannerTheme())) {
                String c = v.getCode() != null ? v.getCode().toUpperCase(Locale.ROOT) : "";
                if (c.contains("NOEL") || c.contains("XMAS")) v.setBannerTheme("CHRISTMAS_RED");
                else if (c.contains("FREE") || c.contains("SHIP") || c.startsWith("TET")) v.setBannerTheme("TET_RED_GOLD");
                else if (c.contains("WELCOME")) v.setBannerTheme("MIDNIGHT_GOLD");
                else v.setBannerTheme(normalizeTheme(v.getBannerTheme(), v.getDiscountType()));
            }
            v.setBannerUrl(bannerGenerator.generateAndStoreBanner(v));
            v.setUpdateDate(Instant.now());
            voucherDAO.update(v);
            count++;
        }
        if (count > 0) {
            evictCache();
        }
        return count;
    }

    private String normalizeTheme(String theme, String discountType) {
        if (theme != null && !theme.isBlank()) {
            String t = theme.trim().toUpperCase(Locale.ROOT);
            if ("APPLE_BLUE".equals(t) || "MIDNIGHT_GOLD".equals(t) || "CHRISTMAS_RED".equals(t)
                    || "TET_RED_GOLD".equals(t) || "TITANIUM_DARK".equals(t)) {
                return t;
            }
        }
        return Voucher.TYPE_PERCENT.equalsIgnoreCase(discountType) ? "APPLE_BLUE" : "MIDNIGHT_GOLD";
    }

    public boolean toggleActive(int id) {
        Voucher v = voucherDAO.findById(Voucher.class, id);
        if (v == null) {
            throw new IllegalArgumentException("Không tìm thấy mã giảm giá.");
        }
        int next = Integer.valueOf(1).equals(v.getActiveFlag()) ? 0 : 1;
        v.setActiveFlag(next);
        v.setUpdateDate(Instant.now());
        voucherDAO.update(v);
        evictCache();
        return next == 1;
    }

    public void incrementUsage(Voucher voucher) {
        if (voucher == null) return;
        int used = voucher.getUsedCount() != null ? voucher.getUsedCount() : 0;
        int limit = voucher.getUsageLimit() != null ? voucher.getUsageLimit() : 0;
        if (limit > 0 && used >= limit) {
            throw new IllegalStateException("Mã giảm giá " + voucher.getCode() + " vừa hết lượt sử dụng.");
        }
        voucher.setUsedCount(used + 1);
        voucher.setUpdateDate(Instant.now());
        voucherDAO.update(voucher);
        evictCache();
    }

    public void decrementUsageByCode(String code) {
        if (code == null || code.isBlank()) return;
        Voucher v = findByCode(code);
        if (v != null && v.getUsedCount() != null && v.getUsedCount() > 0) {
            v.setUsedCount(v.getUsedCount() - 1);
            v.setUpdateDate(Instant.now());
            voucherDAO.update(v);
            evictCache();
        }
    }
}
