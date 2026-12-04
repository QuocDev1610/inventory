package inventory.service;

import inventory.dao.InvoiceDAO;
import inventory.dao.ProductinStockDAO;
import inventory.dao.productInfoDA0;
import inventory.dao.entity.Invoice;
import inventory.dao.entity.ProductInStock;
import inventory.dao.entity.ProductInfo;
import inventory.utils.constant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;


@Service
@Transactional(readOnly = true)
public class DemandForecastService {

    private static final int LOOKBACK_MONTHS = 6;
    private static final double HOLT_ALPHA = 0.45; // Trọng số mức độ gần nhất (Level) Lt​=α⋅yt​+(1−α)⋅(Lt−1​+Tt−1​)
    private static final double HOLT_BETA = 0.25;  // Trọng số xu hướng tăng/giảm (Trend)
    private static final double SERVICE_LEVEL_Z = 1.65; // Mức độ phục vụ ~95% cho Safety Stock

    private final productInfoDA0 productInfoDAO;
    private final ProductinStockDAO productInStockDAO;
    private final InvoiceDAO invoiceDAO;

    public DemandForecastService(productInfoDA0 productInfoDAO,
                                 ProductinStockDAO productInStockDAO,
                                 InvoiceDAO invoiceDAO) {
        this.productInfoDAO = productInfoDAO;
        this.productInStockDAO = productInStockDAO;
        this.invoiceDAO = invoiceDAO;
    }

    public static class ProductForecast {
        private final ProductInfo product;
        private final int currentQty;
        private final int minStock;
        private final BigDecimal unitPrice;
        private final int totalIssued6m;
        private final double olsMonthlyForecast;
        private final double holtMonthlyForecast;
        private final double predictedMonthlyDemand;
        private final double predictedDailyDemand;
        private final double trendSlope;
        private final String trendDirection; // UP, DOWN, STABLE
        private final Integer daysUntilStockout; // null nếu chưa có nhu cầu xuất
        private final int safetyStock;
        private final int dynamicReorderPoint;
        private final int suggestedOrderQty;
        private final Integer orderByDays;
        private final int confidencePct;
        private final String riskLevel; // CRITICAL, WARNING, SAFE
        private final String recommendationText;
        private final List<Integer> monthlyHistory;
        private final List<Double> olsSeries;
        private final List<Double> holtSeries;
        private final double rSquared;

        public ProductForecast(ProductInfo product,
                               int currentQty,
                               int minStock,
                               BigDecimal unitPrice,
                               int totalIssued6m,
                               double olsMonthlyForecast,
                               double holtMonthlyForecast,
                               double predictedMonthlyDemand,
                               double predictedDailyDemand,
                               double trendSlope,
                               String trendDirection,
                               Integer daysUntilStockout,
                               int safetyStock,
                               int dynamicReorderPoint,
                               int suggestedOrderQty,
                               Integer orderByDays,
                               int confidencePct,
                               String riskLevel,
                               String recommendationText,
                               List<Integer> monthlyHistory,
                               List<Double> olsSeries,
                               List<Double> holtSeries,
                               double rSquared) {
            this.product = product;
            this.currentQty = currentQty;
            this.minStock = minStock;
            this.unitPrice = unitPrice;
            this.totalIssued6m = totalIssued6m;
            this.olsMonthlyForecast = olsMonthlyForecast;
            this.holtMonthlyForecast = holtMonthlyForecast;
            this.predictedMonthlyDemand = predictedMonthlyDemand;
            this.predictedDailyDemand = predictedDailyDemand;
            this.trendSlope = trendSlope;
            this.trendDirection = trendDirection;
            this.daysUntilStockout = daysUntilStockout;
            this.safetyStock = safetyStock;
            this.dynamicReorderPoint = dynamicReorderPoint;
            this.suggestedOrderQty = suggestedOrderQty;
            this.orderByDays = orderByDays;
            this.confidencePct = confidencePct;
            this.riskLevel = riskLevel;
            this.recommendationText = recommendationText;
            this.monthlyHistory = monthlyHistory;
            this.olsSeries = olsSeries;
            this.holtSeries = holtSeries;
            this.rSquared = rSquared;
        }

        public ProductInfo getProduct() { return product; }
        public int getCurrentQty() { return currentQty; }
        public int getMinStock() { return minStock; }
        public BigDecimal getUnitPrice() { return unitPrice; }
        public int getTotalIssued6m() { return totalIssued6m; }
        public double getOlsMonthlyForecast() { return olsMonthlyForecast; }
        public double getHoltMonthlyForecast() { return holtMonthlyForecast; }
        public double getPredictedMonthlyDemand() { return predictedMonthlyDemand; }
        public double getPredictedDailyDemand() { return predictedDailyDemand; }
        public double getTrendSlope() { return trendSlope; }
        public String getTrendDirection() { return trendDirection; }
        public Integer getDaysUntilStockout() { return daysUntilStockout; }
        public int getSafetyStock() { return safetyStock; }
        public int getDynamicReorderPoint() { return dynamicReorderPoint; }
        public int getSuggestedOrderQty() { return suggestedOrderQty; }
        public Integer getOrderByDays() { return orderByDays; }
        public int getConfidencePct() { return confidencePct; }
        public String getRiskLevel() { return riskLevel; }
        public String getRecommendationText() { return recommendationText; }
        public List<Integer> getMonthlyHistory() { return monthlyHistory; }
        public List<Double> getOlsSeries() { return olsSeries; }
        public List<Double> getHoltSeries() { return holtSeries; }
        public double getRSquared() { return rSquared; }

        public BigDecimal getEstimatedOrderCost() {
            if (unitPrice == null || suggestedOrderQty <= 0) return BigDecimal.ZERO;
            return unitPrice.multiply(BigDecimal.valueOf(suggestedOrderQty));
        }

        public int getRiskPriority() {
            if ("CRITICAL".equals(riskLevel)) return 0;
            if ("WARNING".equals(riskLevel)) return 1;
            return 2;
        }
    }

    public static class ForecastSummary {
        public int horizonDays;
        public int leadTimeDays;
        public int criticalCount;
        public int warningCount;
        public int safeCount;
        public int totalSuggestedUnits;
        public BigDecimal totalEstimatedBudget = BigDecimal.ZERO;
        public List<ProductForecast> items = new ArrayList<>();
        public List<String> chartLabels = new ArrayList<>();
        public List<Integer> chartCurrentStock = new ArrayList<>();
        public List<Integer> chartPredictedDemand = new ArrayList<>();
        public List<Integer> chartSuggestedQty = new ArrayList<>();
    }

    public ForecastSummary buildForecast(int horizonDays, int leadTimeDays, String keyword, String riskFilter) {
        int safeHorizon = Math.max(7, Math.min(horizonDays, 120));
        int safeLeadTime = Math.max(1, Math.min(leadTimeDays, 30));

        List<ProductInfo> activeProducts = productInfoDAO.findAll("", null, null);
        List<ProductInStock> stockList = productInStockDAO.findAll("", null, null);

        Map<Integer, ProductInStock> stockByProductId = new HashMap<>();
        for (ProductInStock s : stockList) {
            if (s.getProduct() != null && s.getProduct().getId() != null) {
                stockByProductId.put(s.getProduct().getId(), s);
            }
        }

        ZoneId zone = ZoneId.systemDefault();
        YearMonth currentMonth = YearMonth.from(Instant.now().atZone(zone));
        List<YearMonth> windowMonths = new ArrayList<>(LOOKBACK_MONTHS);
        for (int i = LOOKBACK_MONTHS - 1; i >= 0; i--) {
            windowMonths.add(currentMonth.minusMonths(i));
        }
        Instant windowStart = windowMonths.get(0).atDay(1).atStartOfDay(zone).toInstant();

        Map<String, Object> params = new HashMap<>();
        params.put("issueType", constant.MSG_GOODS_ISSUES);
        params.put("fromDate", windowStart);
        List<Invoice> issueInvoices = invoiceDAO.findAll(
                " and model.type = :issueType and model.updateDate >= :fromDate", params, null);

        // Gom chuỗi thời gian xuất kho 6 tháng theo từng productId
        Map<Integer, int[]> monthlyDemandByProduct = new HashMap<>();
        for (Invoice inv : issueInvoices) {
            if (inv.getProduct() == null || inv.getProduct().getId() == null || inv.getUpdateDate() == null) {
                continue;
            }
            YearMonth ym = YearMonth.from(inv.getUpdateDate().atZone(zone));
            int bucketIdx = windowMonths.indexOf(ym);
            if (bucketIdx < 0) continue;

            int pid = inv.getProduct().getId();
            int[] series = monthlyDemandByProduct.computeIfAbsent(pid, k -> new int[LOOKBACK_MONTHS]);
            series[bucketIdx] += (inv.getQty() != null ? inv.getQty() : 0);
        }

        List<ProductForecast> allForecasts = new ArrayList<>();
        for (ProductInfo p : activeProducts) {
            ProductInStock stock = stockByProductId.get(p.getId());
            int currentQty = (stock != null && stock.getQty() != null) ? stock.getQty() : 0;
            BigDecimal unitPrice = (stock != null && stock.getPrice() != null) ? stock.getPrice() : BigDecimal.ZERO;
            int minStock = p.getEffectiveMinStock();
            int[] series = monthlyDemandByProduct.getOrDefault(p.getId(), new int[LOOKBACK_MONTHS]);

            allForecasts.add(computeProductForecast(p, currentQty, minStock, unitPrice, series, safeHorizon, safeLeadTime));
        }

        // Sắp xếp ưu tiên: Nguy cấp -> Cảnh báo -> An toàn, sau đó theo số ngày còn lại ít nhất
        allForecasts.sort(Comparator
                .comparingInt(ProductForecast::getRiskPriority)
                .thenComparing(pf -> pf.getDaysUntilStockout() != null ? pf.getDaysUntilStockout() : Integer.MAX_VALUE)
                .thenComparing(Comparator.comparingInt(ProductForecast::getSuggestedOrderQty).reversed()));

        ForecastSummary summary = new ForecastSummary();
        summary.horizonDays = safeHorizon;
        summary.leadTimeDays = safeLeadTime;

        String kw = (keyword != null) ? keyword.trim().toLowerCase(Locale.ROOT) : "";
        String rf = (riskFilter != null) ? riskFilter.trim().toLowerCase(Locale.ROOT) : "all";

        for (ProductForecast pf : allForecasts) {
            if ("CRITICAL".equals(pf.getRiskLevel())) summary.criticalCount++;
            else if ("WARNING".equals(pf.getRiskLevel())) summary.warningCount++;
            else summary.safeCount++;

            summary.totalSuggestedUnits += pf.getSuggestedOrderQty();
            summary.totalEstimatedBudget = summary.totalEstimatedBudget.add(pf.getEstimatedOrderCost());

            boolean matchKw = kw.isEmpty()
                    || (pf.getProduct().getCode() != null && pf.getProduct().getCode().toLowerCase(Locale.ROOT).contains(kw))
                    || (pf.getProduct().getName() != null && pf.getProduct().getName().toLowerCase(Locale.ROOT).contains(kw));
            boolean matchRisk = "all".equals(rf)
                    || ("critical".equals(rf) && "CRITICAL".equals(pf.getRiskLevel()))
                    || ("warning".equals(rf) && "WARNING".equals(pf.getRiskLevel()))
                    || ("action".equals(rf) && !"SAFE".equals(pf.getRiskLevel()))
                    || ("safe".equals(rf) && "SAFE".equals(pf.getRiskLevel()));

            if (matchKw && matchRisk) {
                summary.items.add(pf);
            }
        }

        // Dữ liệu biểu đồ Top 8 sản phẩm ưu tiên nhập/nhu cầu cao nhất
        int chartLimit = Math.min(8, allForecasts.size());
        for (int i = 0; i < chartLimit; i++) {
            ProductForecast pf = allForecasts.get(i);
            String label = pf.getProduct().getCode() != null ? pf.getProduct().getCode() : pf.getProduct().getName();
            summary.chartLabels.add(label);
            summary.chartCurrentStock.add(pf.getCurrentQty());
            summary.chartPredictedDemand.add((int) Math.round(pf.getPredictedDailyDemand() * safeHorizon));
            summary.chartSuggestedQty.add(pf.getSuggestedOrderQty());
        }

        return summary;
    }

    private ProductForecast computeProductForecast(ProductInfo product,
                                                   int currentQty,
                                                   int minStock,
                                                   BigDecimal unitPrice,
                                                   int[] series,
                                                   int horizonDays,
                                                   int leadTimeDays) {
        int n = series.length;
        int totalIssued = 0;
        int activeMonths = 0;
        int firstNonZeroIdx = -1;
        List<Integer> historyList = new ArrayList<>(n);

        for (int i = 0; i < n; i++) {
            totalIssued += series[i];
            historyList.add(series[i]);
            if (series[i] > 0) {
                activeMonths++;
                if (firstNonZeroIdx < 0) firstNonZeroIdx = i;
            }
        }

        // 1. Mô hình A: Hồi quy tuyến tính OLS (y = a + b*t)
        double sumT = 0, sumY = 0, sumTT = 0, sumTY = 0;
        for (int t = 0; t < n; t++) {
            sumT += t;
            sumY += series[t];
            sumTT += t * t;
            sumTY += t * series[t];
        }
        double denom = (n * sumTT) - (sumT * sumT);
        double slope = (denom != 0) ? ((n * sumTY) - (sumT * sumY)) / denom : 0.0;
        double intercept = (sumY - slope * sumT) / n;
        double olsNextMonth = Math.max(0.0, intercept + slope * n); // số lượng bán tháng tới



        double meanY = sumY / n;
        double ssTot = 0, ssRes = 0;
        List<Double> olsSeries = new ArrayList<>(n + 1);
        for (int t = 0; t < n; t++) {
            double pred = intercept + slope * t;
            olsSeries.add(round2(Math.max(0.0, pred)));
            ssTot += Math.pow(series[t] - meanY, 2);
            ssRes += Math.pow(series[t] - pred, 2);
        }
        olsSeries.add(round2(olsNextMonth));
        double r2 = (ssTot > 1e-6) ? Math.max(0.0, Math.min(1.0, 1.0 - (ssRes / ssTot))) : 0.5; // xu hướng dữ liệu

        // 2. Mô hình B: Làm mượt hàm mũ kép Holt (Level + Trend)
        double level = series[0];
        double trend = (n > 1) ? (series[1] - series[0]) * 0.5 : 0.0;
        List<Double> holtSeries = new ArrayList<>(n + 1);
        holtSeries.add(round2(level));
        for (int t = 1; t < n; t++) {
            double prevLevel = level;
            level = HOLT_ALPHA * series[t] + (1.0 - HOLT_ALPHA) * (level + trend);
            trend = HOLT_BETA * (level - prevLevel) + (1.0 - HOLT_BETA) * trend;
            holtSeries.add(round2(Math.max(0.0, level)));
        }
        double holtNextMonth = Math.max(0.0, level + trend);
        holtSeries.add(round2(holtNextMonth));

        // 3. Kết hợp Ensemble (40% OLS + 60% Holt) + chuẩn hóa theo chu kỳ bán thực tế
        double ensembleMonthly = 0.0;
        if (totalIssued > 0) {
            int observedSpan = Math.max(1, n - firstNonZeroIdx);
            double activeAvgMonthly = (double) totalIssued / observedSpan;
            double blended = 0.40 * olsNextMonth + 0.60 * holtNextMonth;
            // Tránh dự báo tụt về 0 quá sớm khi mới có giao dịch gần đây
            ensembleMonthly = Math.max(blended, activeAvgMonthly * 0.55);
        }
        double predictedDaily = ensembleMonthly / 30.0;

        // 4. Độ lệch chuẩn & Tồn kho an toàn (Safety Stock) + Điểm đặt hàng động (Dynamic ROP)
        double variance = ssTot / n;
        double stdMonthly = Math.sqrt(variance);
        double stdDaily = stdMonthly / Math.sqrt(30.0);
        int safetyStock = (totalIssued > 0)
                ? (int) Math.ceil(SERVICE_LEVEL_Z * stdDaily * Math.sqrt(leadTimeDays))
                : 0;
        safetyStock = Math.max(safetyStock, Math.max(1, minStock / 3));

        int leadTimeDemand = (int) Math.ceil(predictedDaily * leadTimeDays);
        int dynamicRop = Math.max(minStock, leadTimeDemand + safetyStock);

        // 5. Dự báo số ngày còn lại trước khi hết hàng (Days of Supply)
        Integer daysUntilStockout;
        if (currentQty <= 0) {
            daysUntilStockout = 0;
        } else if (predictedDaily > 0.001) {
            daysUntilStockout = (int) Math.max(1, Math.round(currentQty / predictedDaily));
        } else {
            daysUntilStockout = null;
        }

        // 6. Gợi ý số lượng nhập bù cho chu kỳ horizonDays + Safety Stock
        int horizonDemand = (int) Math.ceil(predictedDaily * horizonDays);
        int targetInventory = Math.max(minStock, horizonDemand + safetyStock);
        int suggestedOrderQty = Math.max(0, targetInventory - currentQty);

        // Thời hạn đặt hàng (trừ đi leadTimeDays giao hàng của NCC)
        Integer orderByDays = (daysUntilStockout != null)
                ? Math.max(0, daysUntilStockout - leadTimeDays)
                : null;

        // Phân loại mức rủi ro
        String riskLevel;
        if (currentQty <= 0 || (daysUntilStockout != null && daysUntilStockout <= leadTimeDays)) {
            riskLevel = "CRITICAL";
        } else if (currentQty <= dynamicRop || (daysUntilStockout != null && daysUntilStockout <= horizonDays / 2)) {
            riskLevel = "WARNING";
        } else {
            riskLevel = "SAFE";
        }

        // Xu hướng nhu cầu
        String trendDirection;
        if (slope > 0.45) trendDirection = "UP";
        else if (slope < -0.45) trendDirection = "DOWN";
        else trendDirection = "STABLE";

        // Độ tin cậy dự báo (dựa trên số tháng có dữ liệu xuất + R^2)
        int confidencePct = (totalIssued == 0)
                ? 45
                : (int) Math.min(96, Math.round(52 + activeMonths * 5.5 + r2 * 14));

        // Câu đề xuất hành động tự nhiên bằng tiếng Việt
        String productName = product.getName() != null ? product.getName() : product.getCode();
        String recommendation;
        if (currentQty <= 0) {
            int urgentQty = Math.max(suggestedOrderQty, minStock);
            suggestedOrderQty = urgentQty;
            recommendation = "Cần nhập gấp " + urgentQty + " chiếc " + productName + " ngay hôm nay (đã hết hàng)";
        } else if ("CRITICAL".equals(riskLevel)) {
            int qty = Math.max(suggestedOrderQty, Math.max(1, minStock - currentQty));
            suggestedOrderQty = qty;
            recommendation = "Cần nhập ngay " + qty + " chiếc " + productName
                    + " (ước tính hết hàng sau " + daysUntilStockout + " ngày)";
        } else if ("WARNING".equals(riskLevel) && suggestedOrderQty > 0) {
            int deadline = (orderByDays != null && orderByDays > 0) ? orderByDays : 1;
            recommendation = "Nên nhập thêm " + suggestedOrderQty + " chiếc " + productName
                    + " trước " + deadline + " ngày nữa";
        } else if (daysUntilStockout != null) {
            suggestedOrderQty = 0;
            recommendation = "Tồn kho an toàn (đủ bán ~" + daysUntilStockout + " ngày), chưa cần nhập thêm";
        } else {
            suggestedOrderQty = 0;
            recommendation = "Tồn kho ổn định, chưa phát sinh nhu cầu xuất kho gần đây";
        }

        return new ProductForecast(
                product,
                currentQty,
                minStock,
                unitPrice,
                totalIssued,
                round2(olsNextMonth),
                round2(holtNextMonth),
                round2(ensembleMonthly),
                round2(predictedDaily),
                round2(slope),
                trendDirection,
                daysUntilStockout,
                safetyStock,
                dynamicRop,
                suggestedOrderQty,
                orderByDays,
                confidencePct,
                riskLevel,
                recommendation,
                historyList,
                olsSeries,
                holtSeries,
                round2(r2)
        );
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
