package inventory.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import inventory.dao.StockNotifyRequestDAO;
import inventory.service.DashboardService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import inventory.service.DemandForecastService;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.*;

@Controller
public class StockAlertController {
    private final DashboardService dashboardService;
    private final DemandForecastService demandForecastService;
    private final ObjectMapper objectMapper;
    private final StockNotifyRequestDAO stockNotifyRequestDAO;

    public StockAlertController(DashboardService dashboardService,
                                DemandForecastService demandForecastService,
                                ObjectMapper objectMapper,
                                StockNotifyRequestDAO stockNotifyRequestDAO) {
        this.stockNotifyRequestDAO = stockNotifyRequestDAO;
        this.dashboardService = dashboardService;
        this.demandForecastService = demandForecastService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/stock-alert/list/contacted")
    public String markContacted(@RequestParam int id, RedirectAttributes flash) {
        flash.addFlashAttribute("contactResult", stockNotifyRequestDAO.markContacted(id)
                ? "Đã ghi nhận liên hệ với khách hàng." : "Yêu cầu đã được xử lý hoặc sản phẩm vừa hết hàng.");
        return "redirect:/stock-alert/list";
    }

    @GetMapping({"/stock-alert/list", "/stock-alert/list/"})
    public String list(Model model,
                       @RequestParam(required = false, defaultValue = "") String keyword,
                       @RequestParam(required = false, defaultValue = "all") String severity,
                       @RequestParam(required = false, defaultValue = "30") int horizonDays,
                       @RequestParam(required = false, defaultValue = "5") int leadTimeDays) {
        DashboardService.DashboardSummary summary = dashboardService.getSummary();

        // Tương thích tham số severity cũ ("out" -> "critical", "low" -> "warning")
        String mappedRisk = severity;
        if ("out".equalsIgnoreCase(severity)) mappedRisk = "critical";
        else if ("low".equalsIgnoreCase(severity)) mappedRisk = "warning";

        DemandForecastService.ForecastSummary forecast =
                demandForecastService.buildForecast(horizonDays, leadTimeDays, keyword, mappedRisk);

        model.addAttribute("alerts", dashboardService.getStockAlerts(keyword, severity));
        model.addAttribute("forecast", forecast);
        model.addAttribute("restockRequests", stockNotifyRequestDAO.findReady(null, 30));
        model.addAttribute("outOfStockCount", summary.outOfStockCount);
        model.addAttribute("lowStockCount", summary.lowStockCount);
        model.addAttribute("keyword", keyword);
        model.addAttribute("severity", mappedRisk);
        model.addAttribute("horizonDays", forecast.horizonDays);
        model.addAttribute("leadTimeDays", forecast.leadTimeDays);

        try {
            model.addAttribute("forecastLabelsJson", objectMapper.writeValueAsString(forecast.chartLabels));
            model.addAttribute("forecastStockJson", objectMapper.writeValueAsString(forecast.chartCurrentStock));
            model.addAttribute("forecastDemandJson", objectMapper.writeValueAsString(forecast.chartPredictedDemand));
            model.addAttribute("forecastSuggestedJson", objectMapper.writeValueAsString(forecast.chartSuggestedQty));
            model.addAttribute("forecastSimJson", objectMapper.writeValueAsString(buildSimulationDtos(forecast.items)));
        } catch (JsonProcessingException e) {
            model.addAttribute("forecastLabelsJson", "[]");
            model.addAttribute("forecastStockJson", "[]");
            model.addAttribute("forecastDemandJson", "[]");
            model.addAttribute("forecastSuggestedJson", "[]");
            model.addAttribute("forecastSimJson", "[]");
        }

        return "stock-alert-list";
    }

    @GetMapping("/api/dashboard/alerts-summary")
    @ResponseBody
    public ResponseEntity<?> getAlertSummary() {
        DashboardService.DashboardSummary summary = dashboardService.getSummary();
        int totalAlerts = summary.outOfStockCount + summary.lowStockCount;
        return ResponseEntity.ok(Map.of(
                "totalAlerts", totalAlerts,
                "outOfStockCount", summary.outOfStockCount,
                "lowStockCount", summary.lowStockCount
        ));
    }

    @GetMapping("/api/dashboard/demand-forecast")
    @ResponseBody
    public ResponseEntity<?> getDemandForecastApi(
            @RequestParam(required = false, defaultValue = "30") int horizonDays,
            @RequestParam(required = false, defaultValue = "5") int leadTimeDays) {
        DemandForecastService.ForecastSummary forecast =
                demandForecastService.buildForecast(horizonDays, leadTimeDays, "", "all");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", "Hybrid OLS Linear Regression + Holt Double Exponential Smoothing");
        payload.put("horizonDays", forecast.horizonDays);
        payload.put("leadTimeDays", forecast.leadTimeDays);
        payload.put("criticalCount", forecast.criticalCount);
        payload.put("warningCount", forecast.warningCount);
        payload.put("totalSuggestedUnits", forecast.totalSuggestedUnits);
        payload.put("totalEstimatedBudget", forecast.totalEstimatedBudget);
        payload.put("items", buildSimulationDtos(forecast.items));
        return ResponseEntity.ok(payload);
    }

    private List<Map<String, Object>> buildSimulationDtos(List<DemandForecastService.ProductForecast> items) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (items == null) return rows;

        for (DemandForecastService.ProductForecast pf : items) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("productId", pf.getProduct().getId());
            row.put("code", pf.getProduct().getCode());
            row.put("name", pf.getProduct().getName());
            row.put("currentQty", pf.getCurrentQty());
            row.put("minStock", pf.getMinStock());
            row.put("totalIssued6m", pf.getTotalIssued6m());
            row.put("predictedDailyDemand", pf.getPredictedDailyDemand());
            row.put("predictedMonthlyDemand", pf.getPredictedMonthlyDemand());
            row.put("olsMonthlyForecast", pf.getOlsMonthlyForecast());
            row.put("holtMonthlyForecast", pf.getHoltMonthlyForecast());
            row.put("trendSlope", pf.getTrendSlope());
            row.put("rSquared", pf.getRSquared());
            row.put("daysUntilStockout", pf.getDaysUntilStockout());
            row.put("dynamicReorderPoint", pf.getDynamicReorderPoint());
            row.put("suggestedOrderQty", pf.getSuggestedOrderQty());
            row.put("orderByDays", pf.getOrderByDays());
            row.put("confidencePct", pf.getConfidencePct());
            row.put("riskLevel", pf.getRiskLevel());
            row.put("recommendation", pf.getRecommendationText());
            row.put("monthlyHistory", pf.getMonthlyHistory());
            row.put("olsSeries", pf.getOlsSeries());
            row.put("holtSeries", pf.getHoltSeries());
            rows.add(row);
        }
        return rows;
    }
}
