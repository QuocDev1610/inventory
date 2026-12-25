package inventory.controller;

import inventory.dao.entity.SalesOrder;
import inventory.dao.entity.User;
import inventory.model.ApiResponse;
import inventory.model.paging;
import inventory.service.InvoiceEmailService;
import inventory.service.OrderDocumentService;
import inventory.service.OrderService;
import inventory.utils.constant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.annotation.*;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring5.SpringTemplateEngine;

import javax.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.List;

@Controller
public class AdminOrderController {
    private static final Logger log = LoggerFactory.getLogger(AdminOrderController.class);
    private static final DateTimeFormatter SENT_FMT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private final OrderService orderService;
    private final OrderDocumentService documentService;
    private final InvoiceEmailService invoiceEmailService;
    private final SpringTemplateEngine templateEngine;

    @Autowired
    public AdminOrderController(OrderService orderService,
                                OrderDocumentService documentService,
                                InvoiceEmailService invoiceEmailService,
                                SpringTemplateEngine templateEngine) {
        this.orderService = orderService;
        this.documentService = documentService;
        this.invoiceEmailService = invoiceEmailService;
        this.templateEngine = templateEngine;
    }

    public AdminOrderController(OrderService orderService) {
        this(orderService, new OrderDocumentService(), new InvoiceEmailService(new OrderDocumentService(), null), null);
    }

    @GetMapping({"/order/list", "/order/list/"})
    public String redirectList() {
        return "redirect:/order/list/1";
    }

    @GetMapping("/order/list/{page}")
    public String listOrders(Model model,
                             HttpSession session,
                             @PathVariable int page,
                             @RequestParam(required = false, defaultValue = "") String keyword,
                             @RequestParam(required = false, defaultValue = "ALL") String status,
                             @RequestParam(defaultValue = "ALL") String payment) {
        paging paging = new paging(10);
        paging.setCurrentPage(Math.max(1, page));
        model.addAttribute("orders", orderService.findAllAdmin(keyword, status, payment, paging));
        model.addAttribute("stats", orderService.getOrderStats());
        model.addAttribute("paging", paging);
        model.addAttribute("keyword", keyword);
        model.addAttribute("status", status);
        model.addAttribute("payment", payment);
        transferFlash(model, session);
        return "order-list";
    }

    @GetMapping("/order/view/{id}")
    public String viewOrder(@PathVariable int id, Model model, HttpSession session,
                            @RequestParam(defaultValue = "1") int page,
                            @RequestParam(defaultValue = "") String keyword,
                            @RequestParam(defaultValue = "ALL") String status,
                            @RequestParam(defaultValue = "ALL") String payment) {
        model.addAttribute("page", Math.max(1, page));
        model.addAttribute("keyword", keyword);
        model.addAttribute("status", status);
        model.addAttribute("payment", payment);
        SalesOrder order = orderService.findById(id);
        if (order == null) {
            session.setAttribute(constant.MSG_ERROR, "Không tìm thấy đơn hàng.");
            return "redirect:/order/list/1";
        }
        model.addAttribute("order", order);
        model.addAttribute("invoiceEligible", documentService.isInvoiceEligible(order));
        if (constant.PAY_VIETQR.equals(order.getPaymentMethod())) {
            model.addAttribute("vietQr", orderService.buildVietQrInfo(order));
        }
        transferFlash(model, session);
        return "order-detail";
    }

    @GetMapping("/order/view/{id}/slip")
    public String viewEnterpriseOrderSlip(@PathVariable int id, Model model, HttpSession session) {
        SalesOrder order = orderService.findById(id);
        if (order == null) {
            session.setAttribute(constant.MSG_ERROR, "Không tìm thấy đơn hàng.");
            return "redirect:/order/list/1";
        }
        OrderDocumentService.OrderDocumentView doc = documentService.buildDocumentView(order);
        model.addAttribute("doc", doc);
        model.addAttribute("downloadMode", false);
        model.addAttribute("downloadUrl", "/order/view/" + id + "/slip/download");
        model.addAttribute("invoiceUrl", "/order/view/" + id + "/invoice");
        model.addAttribute("backUrl", "/order/view/" + id);
        return "documents/enterprise-order-slip";
    }

    @GetMapping("/order/view/{id}/slip/download")
    public ResponseEntity<byte[]> downloadEnterpriseOrderSlip(@PathVariable int id) {
        SalesOrder order = orderService.findById(id);
        if (order == null || templateEngine == null) {
            return ResponseEntity.notFound().build();
        }
        OrderDocumentService.OrderDocumentView doc = documentService.buildDocumentView(order);
        Context ctx = new Context(new Locale("vi", "VN"));
        ctx.setVariable("doc", doc);
        ctx.setVariable("downloadMode", true);
        String html = templateEngine.process("documents/enterprise-order-slip", ctx);
        String filename = "PhieuDonHang-" + order.getOrderCode() + ".html";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString())
                .contentType(new MediaType("text", "html", StandardCharsets.UTF_8))
                .body(html.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/order/view/{id}/invoice")
    public String viewEnterpriseVatInvoice(@PathVariable int id, Model model, HttpSession session) {
        SalesOrder order = orderService.findById(id);
        if (order == null) {
            session.setAttribute(constant.MSG_ERROR, "Không tìm thấy đơn hàng.");
            return "redirect:/order/list/1";
        }
        if (!documentService.isInvoiceEligible(order)) {
            session.setAttribute(constant.MSG_ERROR, "Đơn hàng " + order.getOrderCode() + " chưa hoàn tất thanh toán/chuyển khoản nên chưa thể xuất hóa đơn GTGT.");
            return "redirect:/order/view/" + id;
        }
        OrderDocumentService.OrderDocumentView doc = documentService.buildDocumentView(order);
        model.addAttribute("doc", doc);
        model.addAttribute("downloadMode", false);
        model.addAttribute("downloadUrl", "/order/view/" + id + "/invoice/download");
        model.addAttribute("sendEmailUrl", "/order/view/" + id + "/invoice/send-email");
        model.addAttribute("slipUrl", "/order/view/" + id + "/slip");
        model.addAttribute("backUrl", "/order/view/" + id);
        return "documents/enterprise-vat-invoice";
    }

    @GetMapping("/order/view/{id}/invoice/download")
    public ResponseEntity<byte[]> downloadEnterpriseVatInvoice(@PathVariable int id) {
        SalesOrder order = orderService.findById(id);
        if (order == null || templateEngine == null || !documentService.isInvoiceEligible(order)) {
            return ResponseEntity.notFound().build();
        }
        OrderDocumentService.OrderDocumentView doc = documentService.buildDocumentView(order);
        Context ctx = new Context(new Locale("vi", "VN"));
        ctx.setVariable("doc", doc);
        ctx.setVariable("downloadMode", true);
        String html = templateEngine.process("documents/enterprise-vat-invoice", ctx);
        String filename = "HoaDon-GTGT-" + order.getOrderCode() + ".html";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString())
                .contentType(new MediaType("text", "html", StandardCharsets.UTF_8))
                .body(html.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/order/view/{id}/invoice/send-email")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendInvoiceGmailAdmin(
            @PathVariable int id,
            @RequestParam(required = false, defaultValue = "") String email) {
        SalesOrder order = orderService.findById(id);
        if (order == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Không tìm thấy đơn hàng."));
        }
        if (!documentService.isInvoiceEligible(order)) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Đơn hàng chưa hoàn tất thanh toán để phát hành hóa đơn GTGT."));
        }
        InvoiceEmailService.EmailDispatchResult result = invoiceEmailService.sendVatInvoiceEmail(order, email);
        if (!result.isSuccess()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(result.getMessage()));
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("email", result.getEmail());
        payload.put("invoiceCode", result.getInvoiceCode());
        payload.put("orderCode", result.getOrderCode());
        payload.put("sentAt", result.getSentAt());
        payload.put("realEmailSent", result.isRealEmailSent());
        return ResponseEntity.ok(ApiResponse.ok(result.getMessage(), payload));
    }

    @PostMapping("/order/approve/{id}")
    public String approveOrder(@PathVariable int id, HttpSession session,
                               @RequestParam Map<String, String> filters, RedirectAttributes redirect) {
        String actor = currentUsername(session);
        try {
            SalesOrder order = orderService.approveOrder(id, actor);
            session.setAttribute(constant.MSG_SUCCESS,
                    "Đã duyệt đơn " + order.getOrderCode() + ", tự động trừ tồn kho và tạo phiếu xuất kho!");
        } catch (Exception ex) {
            log.warn("Approve order {} failed: {}", id, ex.getMessage());
            session.setAttribute(constant.MSG_ERROR, "Không thể duyệt & xuất kho: " + ex.getMessage());
        }
        return returnToOrder(id, filters, redirect);
    }

    @PostMapping("/order/confirm-payment/{id}")
    public String confirmPayment(@PathVariable int id, HttpSession session,
                               @RequestParam Map<String, String> filters, RedirectAttributes redirect) {
        try {
            SalesOrder order = orderService.confirmPayment(id, currentUsername(session));
            OrderDocumentService.OrderDocumentView doc = documentService.buildDocumentView(order);
            String mailPart;
            if (doc.getCustomerEmail() != null && !doc.getCustomerEmail().isEmpty()) {
                InvoiceEmailService.EmailDispatchResult mailRes = invoiceEmailService.sendVatInvoiceEmail(order, doc.getCustomerEmail());
                mailPart = mailRes.isRealEmailSent()
                        ? " & đã gửi email Hóa đơn GTGT (" + doc.getInvoiceCode() + ") tới Gmail " + doc.getCustomerEmail() + "!"
                        : " & đã mở xuất Hóa đơn GTGT (" + doc.getInvoiceCode() + ") cho Gmail " + doc.getCustomerEmail() + "!";
            } else {
                mailPart = " & đã mở xuất Hóa đơn GTGT (" + doc.getInvoiceCode() + ")!";
            }
            session.setAttribute(constant.MSG_SUCCESS, "Đã xác nhận thanh toán cho đơn " + order.getOrderCode() + mailPart);
        } catch (Exception ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return returnToOrder(id, filters, redirect);
    }

    @PostMapping("/order/shipping/{id}")
    public String markShipping(@PathVariable int id, HttpSession session,
                               @RequestParam Map<String, String> filters, RedirectAttributes redirect) {
        try {
            SalesOrder order = orderService.markShipping(id);
            session.setAttribute(constant.MSG_SUCCESS, "Đơn hàng " + order.getOrderCode() + " đã chuyển sang trạng thái Đang giao hàng.");
        } catch (Exception ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return returnToOrder(id, filters, redirect);
    }

    @PostMapping("/order/complete/{id}")
    public String markCompleted(@PathVariable int id, HttpSession session,
                               @RequestParam Map<String, String> filters, RedirectAttributes redirect) {
        try {
            SalesOrder order = orderService.markCompleted(id);
            session.setAttribute(constant.MSG_SUCCESS, "Đã hoàn thành đơn hàng " + order.getOrderCode() + ".");
        } catch (Exception ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return returnToOrder(id, filters, redirect);
    }

    @PostMapping("/order/cancel/{id}")
    public String cancelOrder(@PathVariable int id,
                              @RequestParam(required = false, defaultValue = "Hủy bởi quản trị viên") String reason,
                              HttpSession session,
                               @RequestParam Map<String, String> filters, RedirectAttributes redirect) {
        try {
            SalesOrder order = orderService.cancelOrder(id, reason, currentUsername(session), null);
            session.setAttribute(constant.MSG_SUCCESS,
                    "Đã hủy đơn hàng " + order.getOrderCode() + " (tồn kho & voucher đã được hoàn trả nếu trước đó đã trừ).");
        } catch (Exception ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return returnToOrder(id, filters, redirect);
    }

    private String returnToOrder(int id, Map<String, String> filters, RedirectAttributes redirect) {
        for (String key : List.of("page", "keyword", "status", "payment")) {
            String value = filters.get(key);
            if (value != null && !value.isBlank()) redirect.addAttribute(key, value);
        }
        return "redirect:/order/view/" + id;
    }

    private String currentUsername(HttpSession session) {
        User u = (session != null) ? (User) session.getAttribute(constant.userInf) : null;
        return u != null ? u.getUserName() : "admin";
    }

    private void transferFlash(Model model, HttpSession session) {
        if (session == null) return;
        Object s = session.getAttribute(constant.MSG_SUCCESS);
        if (s != null) {
            model.addAttribute(constant.MSG_SUCCESS, s);
            session.removeAttribute(constant.MSG_SUCCESS);
        }
        Object e = session.getAttribute(constant.MSG_ERROR);
        if (e != null) {
            model.addAttribute(constant.MSG_ERROR, e);
            session.removeAttribute(constant.MSG_ERROR);
        }
    }
}
