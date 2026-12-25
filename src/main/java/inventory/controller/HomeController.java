package inventory.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import inventory.dao.entity.SalesOrder;
import inventory.dao.entity.ServiceTicket;
import inventory.model.paging;
import inventory.service.DashboardService;
import inventory.service.FlashSaleService;
import inventory.service.OrderService;
import inventory.service.ServiceTicketService;
import inventory.service.VoucherService;
import inventory.utils.constant;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import javax.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.List;

@Controller
public class HomeController {
    private final DashboardService dashboardService;
    private final OrderService orderService;
    private final ServiceTicketService serviceTicketService;
    private final VoucherService voucherService;
    private final FlashSaleService flashSaleService;
    private final ObjectMapper objectMapper;

    public HomeController(DashboardService dashboardService,
                          OrderService orderService,
                          ServiceTicketService serviceTicketService,
                          VoucherService voucherService,
                          FlashSaleService flashSaleService,
                          ObjectMapper objectMapper) {
        this.dashboardService = dashboardService;
        this.orderService = orderService;
        this.serviceTicketService = serviceTicketService;
        this.voucherService = voucherService;
        this.flashSaleService = flashSaleService;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/")
    public String rootLanding() {
        return "redirect:/shop";
    }

    @GetMapping({"/home", "/dashboard"})
    public String viewSneatDashboard(Model model, HttpSession session) {
        DashboardService.DashboardSummary summary = dashboardService.getSummary();
        model.addAttribute("summary", summary);
        model.addAttribute("bestSellers", dashboardService.getBestSellers());

        OrderService.OrderStats orderStats = orderService.getOrderStats();
        paging recentPage = new paging(5);
        recentPage.setCurrentPage(1);
        List<SalesOrder> recentOrders = orderService.findAllAdmin("", "ALL", recentPage);

        List<ServiceTicket> allTickets = serviceTicketService.findAllAdmin("", "ALL", null);
        long openTickets = 0;
        if (allTickets != null) {
            for (ServiceTicket t : allTickets) {
                if (constant.TICKET_OPEN.equals(t.getStatus()) || constant.TICKET_IN_PROGRESS.equals(t.getStatus())) {
                    openTickets++;
                }
            }
        }
        List<inventory.dao.entity.Voucher> activeVouchersList = voucherService.findActivePublicVouchers();
        int activeVouchers = activeVouchersList.size();

        flashSaleService.releaseExpiredHoldsIfNeeded();
        List<inventory.model.ShopProductView> allCatalogProducts = flashSaleService.findAllCatalogProducts();
        List<inventory.model.ShopProductView> flashSales = flashSaleService.extractAdminFlashSalesFrom(allCatalogProducts);
        java.util.Map<Integer, Integer> flashHeldCounts = flashSaleService.getActiveHeldCountsByProduct();
        int flashOpenCount = 0;
        int flashSoldOutCount = 0;
        for (inventory.model.ShopProductView fs : flashSales) {
            String sched = (fs != null && fs.getProduct() != null) ? fs.getProduct().getFlashSaleScheduleStatus() : "OFF";
            boolean outOfStock = (fs != null && fs.getAvailableQty() <= 0);
            if (outOfStock || "SOLD_OUT".equals(sched)) flashSoldOutCount++;
            else if ("ACTIVE".equals(sched)) flashOpenCount++;
        }
        int flashHeldTotal = 0;
        for (Integer c : flashHeldCounts.values()) {
            if (c != null && c > 0) flashHeldTotal += c;
        }

        java.time.ZonedDateTime vnNow = java.time.ZonedDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        String currentDateLabel = vnNow.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy", new java.util.Locale("vi", "VN")));
        if (!currentDateLabel.isEmpty()) {
            currentDateLabel = Character.toUpperCase(currentDateLabel.charAt(0)) + currentDateLabel.substring(1);
        }
        model.addAttribute("currentDateLabel", currentDateLabel);
        model.addAttribute("orderStats", orderStats);
        model.addAttribute("recentOrders", recentOrders);
        model.addAttribute("openWarrantyTickets", openTickets);
        model.addAttribute("activeVoucherCount", activeVouchers);
        model.addAttribute("activeVouchersList", activeVouchersList);
        model.addAttribute("flashSales", flashSales);
        model.addAttribute("flashHeldCounts", flashHeldCounts);
        model.addAttribute("flashOpenCount", flashOpenCount);
        model.addAttribute("flashSoldOutCount", flashSoldOutCount);
        model.addAttribute("flashHeldTotal", flashHeldTotal);
        model.addAttribute("allCatalogProducts", allCatalogProducts);

        if (session != null) {
            Object ok = session.getAttribute(constant.MSG_SUCCESS);
            if (ok != null) {
                model.addAttribute(constant.MSG_SUCCESS, ok);
                session.removeAttribute(constant.MSG_SUCCESS);
            }
            Object err = session.getAttribute(constant.MSG_ERROR);
            if (err != null) {
                model.addAttribute(constant.MSG_ERROR, err);
                session.removeAttribute(constant.MSG_ERROR);
            }
        }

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

    @PostMapping("/dashboard/flash-sale/save")
    public String saveFlashSale(@RequestParam int productId,
                                @RequestParam(required = false) String flashPrice,
                                @RequestParam int quotaQty,
                                @RequestParam(required = false, defaultValue = "false") boolean resetSold,
                                @RequestParam(required = false) String flashStart,
                                @RequestParam(required = false) String flashEnd,
                                HttpSession session) {
        try {
            BigDecimal parsedPrice = null;
            if (flashPrice != null && !flashPrice.trim().isEmpty()) {
                String clean = flashPrice.replaceAll("[^0-9]", "");
                if (!clean.isEmpty()) {
                    parsedPrice = new BigDecimal(clean);
                }
            }
            java.time.Instant startAt = parseVnDateTimeLocal(flashStart);
            java.time.Instant endAt = parseVnDateTimeLocal(flashEnd);
            flashSaleService.configureFlashSale(productId, parsedPrice, quotaQty, resetSold, startAt, endAt);
            session.setAttribute(constant.MSG_SUCCESS, "Đã cập nhật thiết bị Flash Sale thành công!");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return "redirect:/dashboard#flashSaleControl";
    }

    private java.time.Instant parseVnDateTimeLocal(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            java.time.LocalDateTime ldt = java.time.LocalDateTime.parse(raw.trim());
            return ldt.atZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
        } catch (Exception ex) {
            throw new IllegalArgumentException("Định dạng thời gian Flash Sale không hợp lệ.");
        }
    }

    @PostMapping("/dashboard/flash-sale/reset")
    public String resetFlashSale(@RequestParam int productId, HttpSession session) {
        try {
            flashSaleService.resetFlashSaleSold(productId);
            session.setAttribute(constant.MSG_SUCCESS, "Đã làm mới số lượng đã bán về 0 cho sản phẩm Flash Sale.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return "redirect:/dashboard#flashSaleControl";
    }

    @PostMapping("/dashboard/flash-sale/remove")
    public String removeFlashSale(@RequestParam int productId, HttpSession session) {
        flashSaleService.removeFlashSale(productId);
        session.setAttribute(constant.MSG_SUCCESS, "Đã gỡ sản phẩm khỏi danh sách Flash Sale.");
        return "redirect:/dashboard#flashSaleControl";
    }

    @PostMapping("/dashboard/flash-sale/release-expired")
    public String releaseExpiredFlashHolds(HttpSession session) {
        int released = flashSaleService.releaseExpiredHoldsAt(System.currentTimeMillis());
        if (released > 0) {
            session.setAttribute(constant.MSG_SUCCESS,
                    "Đã hoàn lại " + released + " suất Flash Sale quá hạn giữ 15 phút về kho ưu đãi.");
        } else {
            session.setAttribute(constant.MSG_SUCCESS,
                    "Tất cả suất Flash Sale đang giữ đều còn trong hạn 15 phút.");
        }
        return "redirect:/dashboard#flashSaleControl";
    }
}
