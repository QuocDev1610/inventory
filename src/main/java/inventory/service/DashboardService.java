package inventory.service;

import inventory.dao.*;
import inventory.dao.entity.*;
import inventory.model.paging;
import inventory.utils.constant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class DashboardService {
    @javax.persistence.PersistenceContext
    private javax.persistence.EntityManager entityManager;

    /** Units sold across completed orders, independent of recent-order pagination. */
    public List<javax.persistence.Tuple> getBestSellers() {
        return entityManager.createQuery(
                "select p.name as productName, p.code as sku, p.imgUrl as photo, sum(i.qty) as units " +
                "from SalesOrderItem i join i.product p join i.order o " +
                "where i.activeFlag = 1 and o.activeFlag = 1 and o.status = :completed " +
                "group by p.id, p.name, p.code, p.imgUrl order by sum(i.qty) desc, p.id asc",
                javax.persistence.Tuple.class)
            .setParameter("completed", constant.ORDER_COMPLETED)
            .setMaxResults(4)
            .getResultList();
    }

    private final productInfoDA0 productInfoDAO;
    private final CategoryDAO categoryDAO;
    private final SupplierDAO supplierDAO;
    private final ProductinStockDAO productInStockDAO;
    private final InvoiceDAO invoiceDAO;
    private final HistoryDAO historyDAO;

    public DashboardService(productInfoDA0 productInfoDAO,
                            CategoryDAO categoryDAO,
                            SupplierDAO supplierDAO,
                            ProductinStockDAO productInStockDAO,
                            InvoiceDAO invoiceDAO,
                            HistoryDAO historyDAO) {
        this.productInfoDAO = productInfoDAO;
        this.categoryDAO = categoryDAO;
        this.supplierDAO = supplierDAO;
        this.productInStockDAO = productInStockDAO;
        this.invoiceDAO = invoiceDAO;
        this.historyDAO = historyDAO;
    }

    public static class StockAlertItem {
        private final ProductInfo product;
        private final int currentQty;
        private final int minStock;
        private final BigDecimal currentPrice;

        public StockAlertItem(ProductInfo product, int currentQty, int minStock, BigDecimal currentPrice) {
            this.product = product;
            this.currentQty = currentQty;
            this.minStock = minStock;
            this.currentPrice = currentPrice;
        }

        public ProductInfo getProduct() { return product; }
        public int getCurrentQty() { return currentQty; }
        public int getMinStock() { return minStock; }
        public BigDecimal getCurrentPrice() { return currentPrice; }
        public boolean isOutOfStock() { return currentQty <= 0; }
    }

    public static class CategoryStockStat {
        private final String categoryName;
        private final int skuCount;
        private final int stockUnits;
        private final BigDecimal stockValue;
        private final double sharePercent;

        public CategoryStockStat(String categoryName, int skuCount, int stockUnits, BigDecimal stockValue, double sharePercent) {
            this.categoryName = categoryName;
            this.skuCount = skuCount;
            this.stockUnits = stockUnits;
            this.stockValue = stockValue != null ? stockValue : BigDecimal.ZERO;
            this.sharePercent = sharePercent;
        }

        public String getCategoryName() { return categoryName; }
        public int getSkuCount() { return skuCount; }
        public int getStockUnits() { return stockUnits; }
        public BigDecimal getStockValue() { return stockValue; }
        public double getSharePercent() { return sharePercent; }
    }

    public static class DashboardSummary {
        public long totalProducts;
        public long totalCategories;
        public long totalSuppliers;
        public long totalStockUnits;
        public BigDecimal totalStockValue = BigDecimal.ZERO;
        public long receiptCount30d;
        public long issueCount30d;
        public int totalReceipt6m;
        public int totalIssue6m;
        public int netUnitFlow6m;
        public int outOfStockCount;
        public int lowStockCount;
        public List<StockAlertItem> alertItems = new ArrayList<>();
        public List<CategoryStockStat> categoryStats = new ArrayList<>();
        public List<History> recentHistories = new ArrayList<>();
        public List<String> monthLabels = new ArrayList<>();
        public List<Integer> monthlyReceiptQty = new ArrayList<>();
        public List<Integer> monthlyIssueQty = new ArrayList<>();
    }

    public DashboardSummary getSummary() {
        DashboardSummary summary = new DashboardSummary();

        List<ProductInfo> activeProducts = productInfoDAO.findAll("", null, null);
        List<Category> activeCategories = categoryDAO.findAll("", null, null);
        List<Supplier> activeSuppliers = supplierDAO.findAll("", null, null);
        List<ProductInStock> stockList = productInStockDAO.findAll("", null, null);

        summary.totalProducts = activeProducts.size();
        summary.totalCategories = activeCategories.size();
        summary.totalSuppliers = activeSuppliers.size();

        Map<Integer, ProductInStock> stockByProductId = new HashMap<>();
        for (ProductInStock s : stockList) {
            int qty = (s.getQty() != null) ? s.getQty() : 0;
            BigDecimal price = (s.getPrice() != null) ? s.getPrice() : BigDecimal.ZERO;
            summary.totalStockUnits += qty;
            summary.totalStockValue = summary.totalStockValue.add(price.multiply(BigDecimal.valueOf(qty)));
            if (s.getProduct() != null && s.getProduct().getId() != null) {
                stockByProductId.put(s.getProduct().getId(), s);
            }
        }

        List<StockAlertItem> alerts = new ArrayList<>();
        Map<String, int[]> catCountUnits = new LinkedHashMap<>();
        Map<String, BigDecimal> catValues = new LinkedHashMap<>();
        for (ProductInfo p : activeProducts) {
            ProductInStock stock = stockByProductId.get(p.getId());
            int qty = (stock != null && stock.getQty() != null) ? stock.getQty() : 0;
            BigDecimal price = (stock != null && stock.getPrice() != null) ? stock.getPrice() : BigDecimal.ZERO;
            int minStock = p.getEffectiveMinStock();

            String catName = (p.getCate() != null && p.getCate().getName() != null && !p.getCate().getName().isBlank())
                    ? p.getCate().getName().trim() : "Khác";
            int[] cu = catCountUnits.computeIfAbsent(catName, k -> new int[2]);
            cu[0] += 1;
            cu[1] += qty;
            catValues.merge(catName, price.multiply(BigDecimal.valueOf(qty)), BigDecimal::add);

            if (qty <= 0) {
                summary.outOfStockCount++;
                alerts.add(new StockAlertItem(p, qty, minStock, price));
            } else if (qty <= minStock) {
                summary.lowStockCount++;
                alerts.add(new StockAlertItem(p, qty, minStock, price));
            }
        }
        alerts.sort(Comparator.comparingInt(StockAlertItem::getCurrentQty));
        summary.alertItems = alerts;

        long totalUnitsSafe = Math.max(1L, summary.totalStockUnits);
        List<CategoryStockStat> catStats = new ArrayList<>();
        for (Map.Entry<String, int[]> entry : catCountUnits.entrySet()) {
            String catName = entry.getKey();
            int skuCnt = entry.getValue()[0];
            int units = entry.getValue()[1];
            BigDecimal val = catValues.getOrDefault(catName, BigDecimal.ZERO);
            double pct = Math.round((units * 1000.0) / totalUnitsSafe) / 10.0;
            catStats.add(new CategoryStockStat(catName, skuCnt, units, val, pct));
        }
        catStats.sort(Comparator.comparingInt(CategoryStockStat::getStockUnits).reversed());
        summary.categoryStats = catStats;

        // Thống kê nhập xuất 6 tháng gần nhất & 30 ngày qua
        ZoneId zone = ZoneId.systemDefault();
        Instant now = Instant.now();
        Instant thirtyDaysAgo = now.minus(30, ChronoUnit.DAYS);
        YearMonth currentMonth = YearMonth.from(now.atZone(zone));
        Map<YearMonth, Integer> receiptByMonth = new LinkedHashMap<>();
        Map<YearMonth, Integer> issueByMonth = new LinkedHashMap<>();

        for (int i = 5; i >= 0; i--) {
            YearMonth ym = currentMonth.minusMonths(i);
            receiptByMonth.put(ym, 0);
            issueByMonth.put(ym, 0);
        }

        Instant sixMonthsStart = currentMonth.minusMonths(5).atDay(1).atStartOfDay(zone).toInstant();
        Map<String, Object> invParams = new HashMap<>();
        invParams.put("fromDate", sixMonthsStart);
        List<Invoice> recentInvoices = invoiceDAO.findAll(" and model.updateDate >= :fromDate", invParams, null);

        for (Invoice inv : recentInvoices) {
            if (inv.getUpdateDate() == null) continue;
            boolean isReceipt = Integer.valueOf(constant.MSG_GOODS_RECIEPT).equals(inv.getType());
            boolean isIssue = Integer.valueOf(constant.MSG_GOODS_ISSUES).equals(inv.getType());
            int qty = inv.getQty() != null ? inv.getQty() : 0;

            if (!inv.getUpdateDate().isBefore(thirtyDaysAgo)) {
                if (isReceipt) summary.receiptCount30d++;
                if (isIssue) summary.issueCount30d++;
            }

            YearMonth ym = YearMonth.from(inv.getUpdateDate().atZone(zone));
            if (isReceipt && receiptByMonth.containsKey(ym)) {
                receiptByMonth.put(ym, receiptByMonth.get(ym) + qty);
            } else if (isIssue && issueByMonth.containsKey(ym)) {
                issueByMonth.put(ym, issueByMonth.get(ym) + qty);
            }
        }

        DateTimeFormatter monthFmt = DateTimeFormatter.ofPattern("MM/yyyy");
        int sumReceipts = 0;
        int sumIssues = 0;
        for (YearMonth ym : receiptByMonth.keySet()) {
            int rQty = receiptByMonth.get(ym);
            int iQty = issueByMonth.get(ym);
            summary.monthLabels.add(ym.format(monthFmt));
            summary.monthlyReceiptQty.add(rQty);
            summary.monthlyIssueQty.add(iQty);
            sumReceipts += rQty;
            sumIssues += iQty;
        }
        summary.totalReceipt6m = sumReceipts;
        summary.totalIssue6m = sumIssues;
        summary.netUnitFlow6m = sumReceipts - sumIssues;

        summary.recentHistories = historyDAO.findAll(" order by model.updateDate desc", null, new paging(6));
        return summary;
    }

    public List<StockAlertItem> getStockAlerts(String keyword, String severity) {
        DashboardSummary summary = getSummary();
        List<StockAlertItem> filtered = new ArrayList<>();
        String kw = (keyword != null) ? keyword.trim().toLowerCase(Locale.ROOT) : "";

        for (StockAlertItem item : summary.alertItems) {
            if ("out".equalsIgnoreCase(severity) && item.getCurrentQty() > 0) {
                continue;
            }
            if ("low".equalsIgnoreCase(severity) && item.getCurrentQty() <= 0) {
                continue;
            }
            if (!kw.isEmpty()) {
                String code = item.getProduct().getCode() != null ? item.getProduct().getCode().toLowerCase(Locale.ROOT) : "";
                String name = item.getProduct().getName() != null ? item.getProduct().getName().toLowerCase(Locale.ROOT) : "";
                if (!code.contains(kw) && !name.contains(kw)) {
                    continue;
                }
            }
            filtered.add(item);
        }
        return filtered;
    }
}
