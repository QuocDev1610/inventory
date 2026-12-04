package inventory.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import inventory.service.DashboardService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {
    private final DashboardService dashboardService;
    private final ObjectMapper objectMapper;

    public HomeController(DashboardService dashboardService, ObjectMapper objectMapper) {
        this.dashboardService = dashboardService;
        this.objectMapper = objectMapper;
    }

    @GetMapping({"/", "/home", "/dashboard"})
    public String viewSneatDashboard(Model model) {
        DashboardService.DashboardSummary summary = dashboardService.getSummary();
        model.addAttribute("summary", summary);
        try {
            model.addAttribute("monthLabelsJson", objectMapper.writeValueAsString(summary.monthLabels));
            model.addAttribute("monthlyReceiptJson", objectMapper.writeValueAsString(summary.monthlyReceiptQty));
            model.addAttribute("monthlyIssueJson", objectMapper.writeValueAsString(summary.monthlyIssueQty));
        } catch (JsonProcessingException e) {
            model.addAttribute("monthLabelsJson", "[]");
            model.addAttribute("monthlyReceiptJson", "[]");
            model.addAttribute("monthlyIssueJson", "[]");
        }
        return "sneat-index";
    }
}
