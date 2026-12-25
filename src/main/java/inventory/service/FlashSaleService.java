package inventory.service;

import inventory.dao.productInfoDA0;
import inventory.dao.entity.ProductInfo;
import inventory.model.ShopProductView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class FlashSaleService {
    private static final Logger log = LoggerFactory.getLogger(FlashSaleService.class);

    /** Thời gian giữ suất Flash Sale tối đa: 15 phút */
    public static final int HOLD_DURATION_MINUTES = 15;
    public static final long HOLD_DURATION_MS = HOLD_DURATION_MINUTES * 60L * 1000L;

    private final productInfoDA0 productInfoDAO;
    private final ShopCatalogService catalogService;
    private final TransactionTemplate transactionTemplate;
    private final ConcurrentHashMap<String, FlashHoldRecord> activeHolds = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Object> productLocks = new ConcurrentHashMap<>();

    @Autowired
    public FlashSaleService(productInfoDA0 productInfoDAO,
                            ShopCatalogService catalogService,
                            PlatformTransactionManager transactionManager) {
        this.productInfoDAO = productInfoDAO;
        this.catalogService = catalogService;
        this.transactionTemplate = (transactionManager != null) ? new TransactionTemplate(transactionManager) : null;
    }

    public FlashSaleService(productInfoDA0 productInfoDAO,
                            ShopCatalogService catalogService) {
        this(productInfoDAO, catalogService, null);
    }

    public static class FlashHoldRecord {
        private final String token;
        private final int productId;
        private final int qty;
        private final long expiresAtEpochMs;
        private final BigDecimal unitPrice;

        public FlashHoldRecord(String token, int productId, int qty, long expiresAtEpochMs, BigDecimal unitPrice) {
            this.unitPrice = unitPrice;
            this.token = token;
            this.productId = productId;
            this.qty = qty;
            this.expiresAtEpochMs = expiresAtEpochMs;
        }

        public String getToken() { return token; }
        public int getProductId() { return productId; }
        public int getQty() { return qty; }
        public long getExpiresAtEpochMs() { return expiresAtEpochMs; }
    }

    public static class FlashClaimResult {
        private final boolean flashApplied;
        private final int claimedQty;
        private final int remainingQty;
        private final int totalQty;
        private final int soldQty;
        private final boolean soldOut;
        private final BigDecimal effectivePrice;
        private final String holdToken;
        private final long holdExpiresAtEpochMs;

        public FlashClaimResult(boolean flashApplied, int claimedQty, int remainingQty,
                                int totalQty, int soldQty, boolean soldOut,
                                BigDecimal effectivePrice, String holdToken, long holdExpiresAtEpochMs) {
            this.flashApplied = flashApplied;
            this.claimedQty = claimedQty;
            this.remainingQty = remainingQty;
            this.totalQty = totalQty;
            this.soldQty = soldQty;
            this.soldOut = soldOut;
            this.effectivePrice = effectivePrice != null ? effectivePrice : BigDecimal.ZERO;
            this.holdToken = holdToken != null ? holdToken : "";
            this.holdExpiresAtEpochMs = holdExpiresAtEpochMs;
        }

        public boolean isFlashApplied() { return flashApplied; }
        public int getClaimedQty() { return claimedQty; }
        public int getRemainingQty() { return remainingQty; }
        public int getTotalQty() { return totalQty; }
        public int getSoldQty() { return soldQty; }
        public boolean isSoldOut() { return soldOut; }
        public BigDecimal getEffectivePrice() { return effectivePrice; }
        public String getHoldToken() { return holdToken; }
        public long getHoldExpiresAtEpochMs() { return holdExpiresAtEpochMs; }
    }

    private void evictCatalogCache() {
        if (catalogService != null) {
            catalogService.evictCache();
        }
    }

    public boolean releaseExpiredHoldsIfNeeded() {
        if (activeHolds.isEmpty()) {
            return false;
        }
        long now = System.currentTimeMillis();
        boolean hasExpired = false;
        for (FlashHoldRecord rec : activeHolds.values()) {
            if (rec != null && now >= rec.getExpiresAtEpochMs()) {
                hasExpired = true;
                break;
            }
        }
        if (!hasExpired) {
            return false;
        }
        Integer released = (transactionTemplate != null)
                ? transactionTemplate.execute(status -> releaseExpiredHoldsAt(now))
                : releaseExpiredHoldsAt(now);
        return released != null && released > 0;
    }

    @Scheduled(fixedDelay = 30_000L)
    public void scheduledReleaseExpiredHolds() {
        releaseExpiredHoldsIfNeeded();
    }

    @Transactional
    public int releaseExpiredHoldsAt(long nowEpochMs) {
        if (activeHolds.isEmpty()) return 0;
        int releasedSlots = 0;
        for (Map.Entry<String, FlashHoldRecord> entry : activeHolds.entrySet()) {
            FlashHoldRecord rec = entry.getValue();
            if (rec != null && nowEpochMs >= rec.getExpiresAtEpochMs()) {
                if (activeHolds.remove(entry.getKey(), rec)) {
                    onRollback(() -> activeHolds.putIfAbsent(rec.token, rec));
                    ProductInfo p = productInfoDAO.findById(ProductInfo.class, rec.getProductId());
                    if (p != null) {
                        releaseFlashSaleUnits(p, rec.getQty());
                    }
                    releasedSlots += rec.getQty();
                    log.info("Expired 15m flash sale hold token={} productId={} qty={}",
                            rec.getToken(), rec.getProductId(), rec.getQty());
                }
            }
        }
        return releasedSlots;
    }

    public boolean isHoldValid(String token) {
        if (token == null || token.isBlank()) return false;
        FlashHoldRecord rec = activeHolds.get(token);
        return rec != null && System.currentTimeMillis() < rec.getExpiresAtEpochMs();
    }

    public Map<Integer, Integer> getActiveHeldCountsByProduct() {
        releaseExpiredHoldsIfNeeded();
        Map<Integer, Integer> counts = new java.util.LinkedHashMap<>();
        long now = System.currentTimeMillis();
        for (FlashHoldRecord rec : activeHolds.values()) {
            if (rec != null && now < rec.getExpiresAtEpochMs()) {
                counts.merge(rec.getProductId(), rec.getQty(), Integer::sum);
            }
        }
        return counts;
    }

    private void onRollback(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) action.run();
            }
        });
    }

    // A hold covers exactly one product, one price and the quantity actually reserved.
    private List<FlashHoldRecord> checkedHolds(List<String> tokens, int productId, int qty) {
        List<FlashHoldRecord> holds = new ArrayList<>();
        long now = System.currentTimeMillis();
        long covered = 0;
        for (String token : new java.util.LinkedHashSet<>(tokens)) {
            FlashHoldRecord held = activeHolds.get(token);
            if (held == null || held.productId != productId || held.expiresAtEpochMs <= now
                    || (!holds.isEmpty() && held.unitPrice.compareTo(holds.get(0).unitPrice) != 0)) {
                return List.of();
            }
            holds.add(held);
            covered += held.qty;
        }
        return covered == qty ? holds : List.of();
    }

    public BigDecimal heldPrice(List<String> tokens, int productId, int qty) {
        List<FlashHoldRecord> holds = checkedHolds(tokens, productId, qty);
        return holds.isEmpty() ? null : holds.get(0).unitPrice;
    }

    public void confirmHolds(List<String> tokens, int productId, int qty) {
        List<FlashHoldRecord> holds = checkedHolds(tokens, productId, qty);
        if (holds.isEmpty()) throw new IllegalStateException("Suất Flash Sale đã thay đổi. Vui lòng kiểm tra lại giỏ hàng.");
        for (FlashHoldRecord held : holds) {
            if (!activeHolds.remove(held.token, held)) {
                throw new IllegalStateException("Suất Flash Sale đã hết hạn hoặc đã được sử dụng.");
            }
            onRollback(() -> activeHolds.putIfAbsent(held.token, held));
        }
    }

    @Transactional
    public void releaseHold(String token) {
        if (token == null || token.isBlank()) return;
        FlashHoldRecord removed = activeHolds.remove(token);
        if (removed != null) {
            onRollback(() -> activeHolds.putIfAbsent(token, removed));
            ProductInfo p = productInfoDAO.findById(ProductInfo.class, removed.getProductId());
            if (p != null) {
                releaseFlashSaleUnits(p, removed.getQty());
            }
            log.info("Manually released flash sale hold token={} productId={} qty={}",
                    token, removed.getProductId(), removed.getQty());
        }
    }

    @Transactional
    public int reduceHoldQty(List<String> tokens, int unitsToRelease) {
        if (tokens == null || tokens.isEmpty() || unitsToRelease <= 0) return 0;
        int remainingToRelease = unitsToRelease;
        int totalReleased = 0;
        for (int i = tokens.size() - 1; i >= 0 && remainingToRelease > 0; i--) {
            String tok = tokens.get(i);
            if (tok == null || tok.isBlank()) continue;
            FlashHoldRecord rec = activeHolds.get(tok);
            if (rec == null) {
                tokens.remove(i);
                continue;
            }
            if (rec.getQty() <= remainingToRelease) {
                if (activeHolds.remove(tok, rec)) {
                    ProductInfo p = productInfoDAO.findById(ProductInfo.class, rec.getProductId());
                    if (p != null) {
                        releaseFlashSaleUnits(p, rec.getQty());
                    }
                    remainingToRelease -= rec.getQty();
                    totalReleased += rec.getQty();
                    tokens.remove(i);
                }
            } else {
                int newQty = rec.getQty() - remainingToRelease;
                FlashHoldRecord updated = new FlashHoldRecord(rec.getToken(), rec.getProductId(), newQty, rec.getExpiresAtEpochMs(), rec.unitPrice);
                if (activeHolds.replace(tok, rec, updated)) {
                    ProductInfo p = productInfoDAO.findById(ProductInfo.class, rec.getProductId());
                    if (p != null) {
                        releaseFlashSaleUnits(p, remainingToRelease);
                    }
                    totalReleased += remainingToRelease;
                    remainingToRelease = 0;
                }
            }
        }
        return totalReleased;
    }

    private void clearHoldsForProduct(int productId) {
        activeHolds.entrySet().removeIf(e -> e.getValue() != null && e.getValue().getProductId() == productId);
    }

    public List<ShopProductView> extractFlashSalesFrom(List<ShopProductView> source) {
        List<ShopProductView> flash = new ArrayList<>();
        if (source == null || source.isEmpty()) {
            return flash;
        }
        for (ShopProductView v : source) {
            if (v != null && v.isFlashSaleEnabled() && hasValidFlashDiscountConfigured(v)) {
                flash.add(v);
            }
        }
        flash.sort((a, b) -> {
            int soldOutCmp = Boolean.compare(a.isFlashSaleSoldOut(), b.isFlashSaleSoldOut());
            if (soldOutCmp != 0) return soldOutCmp;
            int remCmp = Integer.compare(a.getFlashSaleRemaining(), b.getFlashSaleRemaining());
            if (remCmp != 0) return remCmp;
            return b.getSellPrice().compareTo(a.getSellPrice());
        });
        return flash;
    }

    public List<ShopProductView> extractAdminFlashSalesFrom(List<ShopProductView> source) {
        List<ShopProductView> list = new ArrayList<>();
        if (source != null) {
            for (ShopProductView v : source) {
                if (v != null && v.getProduct() != null && v.getProduct().isFlashSaleConfigured()) {
                    list.add(v);
                }
            }
        }
        return list;
    }

    /**
     * Danh sách Flash Sale hiển thị trên Admin Dashboard (bao gồm cả khung giờ Sắp chạy / Đã kết thúc để quản trị sửa/gỡ).
     */
    @Transactional
    public List<ShopProductView> findAdminConfiguredFlashSales() {
        releaseExpiredHoldsAt(System.currentTimeMillis());
        List<ShopProductView> all = catalogService.browseProducts("", null, "default", "", false);
        return extractAdminFlashSalesFrom(all);
    }

    private boolean hasValidFlashDiscountConfigured(ShopProductView v) {
        if (v == null || v.getProduct() == null) return false;
        BigDecimal base = v.getSellPrice();
        BigDecimal fp = v.getProduct().getFlashSalePrice();
        if (fp == null || fp.compareTo(BigDecimal.ZERO) <= 0) return false;
        return base == null || base.compareTo(BigDecimal.ZERO) <= 0 || fp.compareTo(base) < 0;
    }

    /**
     * Lấy mốc kết thúc gần nhất (epoch ms) trong các deal Flash Sale đang chạy để đồng bộ đồng hồ đếm ngược ngoài trang chủ.
     */
    public long resolveActiveFlashEndEpochMs(List<ShopProductView> deals) {
        long now = System.currentTimeMillis();
        long earliest = 0L;
        if (deals != null) {
            for (ShopProductView v : deals) {
                if (v != null && v.getProduct() != null && v.getProduct().getFlashSaleEnd() != null) {
                    long endMs = v.getProduct().getFlashSaleEnd().toEpochMilli();
                    if (endMs > now && (earliest == 0L || endMs < earliest)) {
                        earliest = endMs;
                    }
                }
            }
        }
        return earliest;
    }

    @Transactional
    public List<ShopProductView> findConfiguredFlashSales() {
        releaseExpiredHoldsAt(System.currentTimeMillis());
        List<ShopProductView> all = catalogService.browseProducts("", null, "default", "", false);
        return extractFlashSalesFrom(all);
    }

    public List<ShopProductView> findAllCatalogProducts() {
        return catalogService.browseProducts("", null, "default", "", false);
    }

    @Transactional
    public ProductInfo configureFlashSale(int productId, BigDecimal flashPrice, int quotaQty, boolean resetSold) {
        return configureFlashSale(productId, flashPrice, quotaQty, resetSold, null, null);
    }

    @Transactional
    public ProductInfo configureFlashSale(int productId,
                                          BigDecimal flashPrice,
                                          int quotaQty,
                                          boolean resetSold,
                                          Instant startAt,
                                          Instant endAt) {
        if (quotaQty <= 0) {
            throw new IllegalArgumentException("Số suất Flash Sale phải lớn hơn 0.");
        }
        if (startAt != null && endAt != null && !endAt.isAfter(startAt)) {
            throw new IllegalArgumentException("Thời gian kết thúc Flash Sale phải sau thời gian bắt đầu.");
        }
        ProductInfo product = productInfoDAO.findById(ProductInfo.class, productId);
        if (product == null || !Integer.valueOf(1).equals(product.getActiveFlag())) {
            throw new IllegalArgumentException("Sản phẩm không tồn tại hoặc đã ngừng kinh doanh.");
        }

        ShopProductView view = catalogService.getProductView(productId);
        BigDecimal regularPrice = (view != null && view.getSellPrice() != null)
                ? view.getSellPrice() : product.resolveSellPrice(BigDecimal.ZERO);

        BigDecimal resolvedFlashPrice = flashPrice;
        if (resolvedFlashPrice == null || resolvedFlashPrice.compareTo(BigDecimal.ZERO) <= 0) {
            if (regularPrice.compareTo(BigDecimal.ZERO) > 0) {
                resolvedFlashPrice = regularPrice.multiply(new BigDecimal("0.94"))
                        .divide(new BigDecimal("10000"), 0, RoundingMode.HALF_UP)
                        .multiply(new BigDecimal("10000"));
                if (resolvedFlashPrice.compareTo(regularPrice) >= 0) {
                    resolvedFlashPrice = regularPrice.subtract(new BigDecimal("10000")).max(new BigDecimal("1000"));
                }
            } else {
                resolvedFlashPrice = regularPrice;
            }
        }
        if (regularPrice.compareTo(BigDecimal.ZERO) > 0 && resolvedFlashPrice.compareTo(regularPrice) >= 0) {
            String formattedRegular = String.format(Locale.US, "%,.0f", regularPrice).replace(',', '.');
            throw new IllegalArgumentException("Giá Flash Sale phải nhỏ hơn giá niêm yết (" + formattedRegular + " ₫) — không được giảm 0%.");
        }

        product.setFlashSaleActive(1);
        product.setFlashSalePrice(resolvedFlashPrice);
        product.setFlashSaleQty(quotaQty);
        product.setFlashSaleStart(startAt);
        product.setFlashSaleEnd(endAt);
        if (resetSold || product.getFlashSaleSold() == null) {
            product.setFlashSaleSold(0);
            clearHoldsForProduct(productId);
        } else if (product.getFlashSaleSold() > quotaQty) {
            product.setFlashSaleSold(quotaQty);
        }
        product.setUpdateDate(Instant.now());
        productInfoDAO.update(product);
        evictCatalogCache();
        log.info("Configured flash sale productId={} price={} qty={} sold={} start={} end={}",
                productId, resolvedFlashPrice, quotaQty, product.getFlashSaleSold(), startAt, endAt);
        return product;
    }

    @Transactional
    public void removeFlashSale(int productId) {
        ProductInfo product = productInfoDAO.findById(ProductInfo.class, productId);
        if (product == null) return;
        clearHoldsForProduct(productId);
        product.setFlashSaleActive(0);
        product.setFlashSaleSold(0);
        product.setFlashSaleStart(null);
        product.setFlashSaleEnd(null);
        product.setUpdateDate(Instant.now());
        productInfoDAO.update(product);
        evictCatalogCache();
        log.info("Disabled flash sale productId={}", productId);
    }

    @Transactional
    public void resetFlashSaleSold(int productId) {
        ProductInfo product = productInfoDAO.findById(ProductInfo.class, productId);
        if (product == null) return;
        if (!product.isFlashSaleConfigured()) {
            throw new IllegalStateException("Sản phẩm hiện không nằm trong danh sách Flash Sale.");
        }
        clearHoldsForProduct(productId);
        product.setFlashSaleSold(0);
        product.setUpdateDate(Instant.now());
        productInfoDAO.update(product);
        evictCatalogCache();
        log.info("Reset flash sale sold count productId={}", productId);
    }

    /**
     * Strictly claims Flash Sale quota with a 15-minute hold timer.
     * Automatically sweeps any expired holds first so freed slots are immediately available.
     */
    @Transactional
    public FlashClaimResult claimFlashSaleStrict(int productId, int requestedQty) {
        Object lock = productLocks.computeIfAbsent(productId, k -> new Object());
        synchronized (lock) {
            long nowMs = System.currentTimeMillis();
            releaseExpiredHoldsAt(nowMs);

            int qty = Math.max(1, requestedQty);
            ProductInfo product = productInfoDAO.findById(ProductInfo.class, productId);
            if (product == null || !Integer.valueOf(1).equals(product.getActiveFlag())) {
                throw new IllegalArgumentException("Sản phẩm không tồn tại.");
            }
            productInfoDAO.lockForSale(product);
            if (!product.isFlashSaleEnabled()) {
                throw new IllegalStateException("Sản phẩm này hiện không còn trong chương trình Flash Sale.");
            }
            int remaining = product.getFlashSaleRemaining();
            if (remaining <= 0) {
                throw new IllegalStateException("Số lượng Flash Sale của \"" + product.getName() + "\" đã bán hết!");
            }
            if (qty > remaining) {
                throw new IllegalStateException("Flash Sale chỉ còn " + remaining + " suất cho sản phẩm này.");
            }

            ShopProductView view = catalogService.getProductView(productId);
            int stockQty = view != null ? view.getAvailableQty() : 0;
            if (stockQty < qty) {
                throw new IllegalStateException("Kho hiện chỉ còn " + stockQty + " sản phẩm khả dụng.");
            }

            BigDecimal basePrice = view != null ? view.getSellPrice() : product.resolveSellPrice(BigDecimal.ZERO);
            BigDecimal effectivePrice = product.resolveEffectiveFlashPrice(basePrice);

            int newSold = product.getEffectiveFlashSaleSold() + qty;
            product.setFlashSaleSold(newSold);
            product.setUpdateDate(Instant.now());
            productInfoDAO.update(product);
            evictCatalogCache();

            String token = UUID.randomUUID().toString();
            long expiresAtMs = nowMs + HOLD_DURATION_MS;
            FlashHoldRecord hold = new FlashHoldRecord(token, productId, qty, expiresAtMs, effectivePrice);
            activeHolds.put(token, hold);
            onRollback(() -> activeHolds.remove(token, hold));

            int nextRemaining = Math.max(0, product.getEffectiveFlashSaleQty() - newSold);
            log.info("Claimed flash sale productId={} qty={} token={} expiresIn={}m remaining={}/{}",
                    productId, qty, token, HOLD_DURATION_MINUTES, nextRemaining, product.getEffectiveFlashSaleQty());
            return new FlashClaimResult(true, qty, nextRemaining, product.getEffectiveFlashSaleQty(),
                    newSold, nextRemaining <= 0, effectivePrice, token, expiresAtMs);
        }
    }

    @Transactional
    public void releaseFlashSaleUnits(ProductInfo product, int qty) {
        if (product == null || qty <= 0) return;
        productInfoDAO.lockForSale(product);
        if (!product.isFlashSaleConfigured()) return;
        int sold = product.getEffectiveFlashSaleSold();
        if (sold <= 0) return;
        product.setFlashSaleSold(Math.max(0, sold - qty));
        product.setUpdateDate(Instant.now());
        productInfoDAO.update(product);
        evictCatalogCache();
    }

    @Transactional
    public void seedDefaultFlashSalesIfEmpty() {
        List<ShopProductView> existing = findConfiguredFlashSales();
        if (!existing.isEmpty()) return;

        List<ShopProductView> all = catalogService.browseProducts("", null, "default", "", true);
        int[] defaultQuotas = {3, 4, 5, 6};
        BigDecimal[] discountFactors = {
                new BigDecimal("0.93"),
                new BigDecimal("0.94"),
                new BigDecimal("0.95"),
                new BigDecimal("0.92")
        };
        int seeded = 0;
        for (ShopProductView v : all) {
            if (v == null || v.getProduct() == null || !v.isInStock()) continue;
            if (v.getSellPrice() == null || v.getSellPrice().compareTo(new BigDecimal("5000000")) < 0) continue;
            ProductInfo p = productInfoDAO.findById(ProductInfo.class, v.getProduct().getId());
            if (p == null) continue;

            BigDecimal flashPrice = v.getSellPrice()
                    .multiply(discountFactors[seeded % discountFactors.length])
                    .divide(new BigDecimal("10000"), 0, RoundingMode.HALF_UP)
                    .multiply(new BigDecimal("10000"));
            int quota = Math.min(defaultQuotas[seeded % defaultQuotas.length], Math.max(1, v.getAvailableQty()));
            p.setFlashSaleActive(1);
            p.setFlashSalePrice(flashPrice);
            p.setFlashSaleQty(quota);
            p.setFlashSaleSold(0);
            p.setUpdateDate(Instant.now());
            productInfoDAO.update(p);
            seeded++;
            if (seeded >= 4) break;
        }
        if (seeded > 0) {
            evictCatalogCache();
            log.info("Seeded {} default Flash Sale products.", seeded);
        }
    }
}
