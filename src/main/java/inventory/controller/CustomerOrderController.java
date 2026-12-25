package inventory.controller;

import inventory.dao.StockNotifyRequestDAO;
import inventory.dao.entity.Role;
import inventory.dao.entity.SalesOrder;
import inventory.dao.entity.User;
import inventory.model.ApiResponse;
import inventory.model.ShopCartItem;
import inventory.service.InvoiceEmailService;
import inventory.service.MemberLoyaltyService;
import inventory.service.OrderDocumentService;
import inventory.service.OrderService;
import inventory.service.ServiceTicketService;
import inventory.service.VoucherService;
import inventory.utils.constant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring5.SpringTemplateEngine;

import javax.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Controller
public class CustomerOrderController {
    private static final Logger log = LoggerFactory.getLogger(CustomerOrderController.class);
    private static final DateTimeFormatter SENT_FMT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private final OrderService orderService;
    private final CartController cartController;
    private final VoucherService voucherService;
    private final OrderDocumentService documentService;
    private final InvoiceEmailService invoiceEmailService;
    private final SpringTemplateEngine templateEngine;
    private MemberLoyaltyService memberLoyaltyService;
    @Autowired
    private StockNotifyRequestDAO stockNotifyRequestDAO;
    @Autowired
    private ServiceTicketService serviceTickets;

    @Value("${app.demo.enabled:true}")
    private boolean demoMode = true;

    @Value("${app.payment.webhook-secret:}")
    private String paymentWebhookSecret = "";

    @Autowired(required = false)
    public void setMemberLoyaltyService(MemberLoyaltyService memberLoyaltyService) {
        this.memberLoyaltyService = memberLoyaltyService;
    }

    @Autowired
    public CustomerOrderController(OrderService orderService,
                                   CartController cartController,
                                   VoucherService voucherService,
                                   OrderDocumentService documentService,
                                   InvoiceEmailService invoiceEmailService,
                                   SpringTemplateEngine templateEngine) {
        this.orderService = orderService;
        this.cartController = cartController;
        this.voucherService = voucherService;
        this.documentService = documentService;
        this.invoiceEmailService = invoiceEmailService;
        this.templateEngine = templateEngine;
    }

    public CustomerOrderController(OrderService orderService,
                                   CartController cartController,
                                   VoucherService voucherService) {
        this(orderService, cartController, voucherService, new OrderDocumentService(),
                new InvoiceEmailService(new OrderDocumentService(), null), null);
    }

    @GetMapping("/checkout")
    public String showCheckout(Model model, HttpSession session) {
        User currentUser = (User) session.getAttribute(constant.userInf);
        if (currentUser == null) return "redirect:/login?redirect=/checkout";

        List<ShopCartItem> items = cartController.refreshCartItems(session);
        if (items.isEmpty()) {
            session.setAttribute(constant.MSG_ERROR, "Giỏ hàng đang trống. Vui lòng chọn sản phẩm trước khi đặt hàng.");
            return "redirect:/cart";
        }

        BigDecimal subtotal = cartController.computeSubtotal(items);
        String appliedCode = cartController.getSessionVoucherCode(session);
        BigDecimal discount = BigDecimal.ZERO;
        if (!appliedCode.isEmpty()) {
            VoucherService.VoucherValidationResult vr = voucherService.validateForOrder(
                    appliedCode, subtotal, currentUser.getId(), null);
            if (vr == null) {
                vr = voucherService.validateForOrder(appliedCode, subtotal);
            }
            if (vr.isValid()) {
                discount = vr.getDiscountAmount();
                appliedCode = vr.getVoucher().getCode();
            } else {
                session.removeAttribute(constant.APPLIED_VOUCHER_SESSION);
                appliedCode = "";
            }
        }

        BigDecimal flashSavings = cartController.computeFlashSavings(items);
        BigDecimal afterVoucher = subtotal.subtract(discount).max(BigDecimal.ZERO);
        MemberLoyaltyService.MemberLoyaltyProfile loyaltyProfile =
                (memberLoyaltyService != null) ? memberLoyaltyService.getProfile(currentUser.getId()) : null;
        BigDecimal memberTierDiscount = (memberLoyaltyService != null && loyaltyProfile != null)
                ? memberLoyaltyService.calculateTierDiscount(loyaltyProfile, afterVoucher)
                : BigDecimal.ZERO;
        BigDecimal afterTier = afterVoucher.subtract(memberTierDiscount).max(BigDecimal.ZERO);
        MemberLoyaltyService.PointsRedemptionPreview pointsPreview = (memberLoyaltyService != null && loyaltyProfile != null)
                ? memberLoyaltyService.calculatePointsRedemption(loyaltyProfile, subtotal, afterTier)
                : new MemberLoyaltyService.PointsRedemptionPreview(0, BigDecimal.ZERO);
        int estimatedEarnPoints = (memberLoyaltyService != null)
                ? memberLoyaltyService.estimateEarnedPoints(afterTier) : 0;

        model.addAttribute("cartItems", items);
        model.addAttribute("subtotal", subtotal);
        model.addAttribute("discountAmount", discount);
        model.addAttribute("memberTierDiscount", memberTierDiscount);
        model.addAttribute("loyaltyProfile", loyaltyProfile);
        model.addAttribute("pointsPreview", pointsPreview);
        model.addAttribute("estimatedEarnPoints", estimatedEarnPoints);
        model.addAttribute("flashSavings", flashSavings);
        model.addAttribute("totalSavings", flashSavings.add(discount).add(memberTierDiscount));
        model.addAttribute("finalTotal", afterTier);
        model.addAttribute("installmentEligible", afterTier.compareTo(OrderService.INSTALLMENT_MIN_AMOUNT) >= 0);
        model.addAttribute("demoMode", demoMode);
        model.addAttribute("voucherCode", appliedCode);
        model.addAttribute("cartCount", cartController.computeTotalQty(items));
        model.addAttribute("activeNav", "cart");
        model.addAttribute("vouchers", voucherService.findActivePublicVouchers());
        model.addAttribute("receiverName", currentUser.getName());
        transferFlash(model, session);
        return "shop/shop-checkout";
    }

    @PostMapping("/checkout")
    public String submitCheckout(@RequestParam String receiverName,
                                 @RequestParam(required = false) BigDecimal displayedSubtotal,
                                 @RequestParam String receiverPhone,
                                 @RequestParam String shippingAddress,
                                 @RequestParam(required = false, defaultValue = "") String note,
                                 @RequestParam(defaultValue = "COD") String paymentMethod,
                                 @RequestParam(required = false, defaultValue = "") String voucherCode,
                                 @RequestParam(required = false, defaultValue = "false") boolean useRewardPoints,
                                 @RequestParam(required = false, defaultValue = "6") Integer installmentMonths,
                                 Model model,
                                 HttpSession session) {
        User currentUser = (User) session.getAttribute(constant.userInf);
        if (currentUser == null) return "redirect:/login?redirect=/checkout";

        List<ShopCartItem> items = cartController.refreshCartItems(session);
        if (items.isEmpty()) {
            session.setAttribute(constant.MSG_ERROR, "Giỏ hàng đang trống.");
            return "redirect:/cart";
        }

        try {
            if (displayedSubtotal == null || cartController.computeSubtotal(items).compareTo(displayedSubtotal) != 0) {
                throw new IllegalStateException("Giá hoặc số lượng trong giỏ đã thay đổi. Vui lòng xem lại tổng tiền và xác nhận lại.");
            }
            SalesOrder created = orderService.placeOrder(
                    currentUser.getId(),
                    items,
                    receiverName,
                    receiverPhone,
                    shippingAddress,
                    note,
                    paymentMethod,
                    voucherCode,
                    useRewardPoints,
                    installmentMonths
            );
            cartController.clearUserCartAfterOrder(session, currentUser.getId());
            session.setAttribute(constant.MSG_SUCCESS, "Đặt hàng thành công! Mã đơn của bạn là " + created.getOrderCode());
            return "redirect:/shop/order-success/" + created.getOrderCode();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            BigDecimal subtotal = cartController.computeSubtotal(items);
            BigDecimal flashSavings = cartController.computeFlashSavings(items);
            BigDecimal discount = BigDecimal.ZERO;
            String validVoucherCode = voucherCode != null ? voucherCode.trim() : "";
            if (!validVoucherCode.isEmpty()) {
                VoucherService.VoucherValidationResult vr = voucherService.validateForOrder(
                        validVoucherCode, subtotal, currentUser.getId(), receiverPhone);
                if (vr == null) {
                    vr = voucherService.validateForOrder(validVoucherCode, subtotal);
                }
                if (vr != null && vr.isValid()) {
                    discount = vr.getDiscountAmount();
                    validVoucherCode = vr.getVoucher().getCode();
                } else {
                    validVoucherCode = "";
                }
            }
            BigDecimal afterVoucher = subtotal.subtract(discount).max(BigDecimal.ZERO);
            MemberLoyaltyService.MemberLoyaltyProfile loyaltyProfile =
                    (memberLoyaltyService != null) ? memberLoyaltyService.getProfile(currentUser.getId()) : null;
            BigDecimal memberTierDiscount = (memberLoyaltyService != null && loyaltyProfile != null)
                    ? memberLoyaltyService.calculateTierDiscount(loyaltyProfile, afterVoucher)
                    : BigDecimal.ZERO;
            BigDecimal afterTier = afterVoucher.subtract(memberTierDiscount).max(BigDecimal.ZERO);
            MemberLoyaltyService.PointsRedemptionPreview pointsPreview = (memberLoyaltyService != null && loyaltyProfile != null)
                    ? memberLoyaltyService.calculatePointsRedemption(loyaltyProfile, subtotal, afterTier)
                    : new MemberLoyaltyService.PointsRedemptionPreview(0, BigDecimal.ZERO);
            model.addAttribute(constant.MSG_ERROR, ex.getMessage());
            model.addAttribute("cartItems", items);
            model.addAttribute("subtotal", subtotal);
            model.addAttribute("discountAmount", discount);
            model.addAttribute("memberTierDiscount", memberTierDiscount);
            model.addAttribute("loyaltyProfile", loyaltyProfile);
            model.addAttribute("pointsPreview", pointsPreview);
            model.addAttribute("estimatedEarnPoints", memberLoyaltyService != null ? memberLoyaltyService.estimateEarnedPoints(afterTier) : 0);
            model.addAttribute("flashSavings", flashSavings);
            model.addAttribute("totalSavings", flashSavings.add(discount).add(memberTierDiscount));
            model.addAttribute("finalTotal", afterTier);
            model.addAttribute("installmentEligible", afterTier.compareTo(OrderService.INSTALLMENT_MIN_AMOUNT) >= 0);
            model.addAttribute("demoMode", demoMode);
            model.addAttribute("cartCount", cartController.computeTotalQty(items));
            model.addAttribute("activeNav", "cart");
            model.addAttribute("vouchers", voucherService.findActivePublicVouchers());
            model.addAttribute("receiverName", receiverName);
            model.addAttribute("receiverPhone", receiverPhone);
            model.addAttribute("shippingAddress", shippingAddress);
            model.addAttribute("note", note);
            model.addAttribute("paymentMethod", paymentMethod);
            model.addAttribute("installmentMonths", installmentMonths);
            model.addAttribute("voucherCode", validVoucherCode);
            return "shop/shop-checkout";
        }
    }

    @GetMapping({"/shop/order-success/{orderCode}", "/my-orders/{orderCode}"})
    public String viewCustomerOrder(@PathVariable String orderCode, Model model, HttpSession session) {
        User currentUser = (session != null) ? (User) session.getAttribute(constant.userInf) : null;
        if (currentUser == null) {
            return "redirect:/login?redirect=/my-orders";
        }

        SalesOrder order = orderService.findByOrderCode(orderCode);
        if (order == null) {
            session.setAttribute(constant.MSG_ERROR, "Không tìm thấy đơn hàng " + orderCode);
            return "redirect:/my-orders";
        }

        Role role = (Role) session.getAttribute(constant.roleName);
        boolean isInternal = role != null && !constant.ROLE_CUSTOMER.equalsIgnoreCase(role.getRoleName());
        boolean isOwner = order.getCustomer() != null && Objects.equals(order.getCustomer().getId(), currentUser.getId());
        if (!isOwner && !isInternal) {
            return "redirect:/access-denied";
        }

        model.addAttribute("order", order);
        OrderDocumentService.OrderDocumentView docView = documentService.buildDocumentView(order);
        model.addAttribute("docView", docView);
        model.addAttribute("invoiceEligible", docView.isInvoiceEligible());
        if (constant.PAY_VIETQR.equals(order.getPaymentMethod())) {
            model.addAttribute("vietQr", orderService.buildVietQrInfo(order));
            long createdMs = order.getCreateDate() != null ? order.getCreateDate().toEpochMilli() : System.currentTimeMillis();
            long expiresMs = createdMs + 15L * 60L * 1000L;
            long remainingSec = Math.max(0L, Math.min(900L, (expiresMs - System.currentTimeMillis()) / 1000L));
            model.addAttribute("vietQrExpiresAtEpochMs", expiresMs);
            model.addAttribute("vietQrRemainingSeconds", remainingSec);
        }
        model.addAttribute("activeNav", "orders");
        model.addAttribute("cartCount", cartController.computeTotalQty(cartController.refreshCartItems(session)));
        transferFlash(model, session);
        return "shop/shop-order-success";
    }

    @GetMapping("/my-orders/{orderCode}/slip")
    public String viewCustomerOrderSlip(@PathVariable String orderCode, Model model, HttpSession session) {
        SalesOrder order = resolveAuthorizedOrder(orderCode, session);
        if (order == null) {
            return "redirect:/my-orders";
        }
        if (!documentService.isInvoiceEligible(order)) {
            session.setAttribute(constant.MSG_ERROR, "Phiếu đơn chuẩn doanh nghiệp & Hóa đơn GTGT sẽ tự động mở sau khi quản trị viên xác nhận đã nhận thanh toán.");
            return "redirect:/my-orders/" + order.getOrderCode();
        }
        OrderDocumentService.OrderDocumentView doc = documentService.buildDocumentView(order);
        model.addAttribute("doc", doc);
        model.addAttribute("downloadMode", false);
        model.addAttribute("downloadUrl", "/my-orders/" + order.getOrderCode() + "/slip/download");
        model.addAttribute("invoiceUrl", "/my-orders/" + order.getOrderCode() + "/invoice");
        model.addAttribute("backUrl", "/my-orders/" + order.getOrderCode());
        return "documents/enterprise-order-slip";
    }

    @GetMapping("/my-orders/{orderCode}/slip/download")
    public ResponseEntity<byte[]> downloadCustomerOrderSlip(@PathVariable String orderCode, HttpSession session) {
        SalesOrder order = resolveAuthorizedOrder(orderCode, session);
        if (order == null || templateEngine == null || !documentService.isInvoiceEligible(order)) {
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

    @GetMapping("/my-orders/{orderCode}/invoice")
    public String viewCustomerInvoice(@PathVariable String orderCode, Model model, HttpSession session) {
        SalesOrder order = resolveAuthorizedOrder(orderCode, session);
        if (order == null) {
            return "redirect:/my-orders";
        }
        if (!documentService.isInvoiceEligible(order)) {
            session.setAttribute(constant.MSG_ERROR, "Hóa đơn GTGT sẽ tự động mở ngay sau khi quản trị viên xác nhận đã nhận thanh toán.");
            return "redirect:/my-orders/" + order.getOrderCode();
        }
        OrderDocumentService.OrderDocumentView doc = documentService.buildDocumentView(order);
        model.addAttribute("doc", doc);
        model.addAttribute("downloadMode", false);
        model.addAttribute("downloadUrl", "/my-orders/" + order.getOrderCode() + "/invoice/download");
        model.addAttribute("sendEmailUrl", "/my-orders/" + order.getOrderCode() + "/invoice/send-email");
        model.addAttribute("slipUrl", "/my-orders/" + order.getOrderCode() + "/slip");
        model.addAttribute("backUrl", "/my-orders/" + order.getOrderCode());
        return "documents/enterprise-vat-invoice";
    }

    @GetMapping("/my-orders/{orderCode}/invoice/download")
    public ResponseEntity<byte[]> downloadCustomerInvoice(@PathVariable String orderCode, HttpSession session) {
        SalesOrder order = resolveAuthorizedOrder(orderCode, session);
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

    @PostMapping("/my-orders/{orderCode}/invoice/send-email")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendCustomerInvoiceGmail(
            @PathVariable String orderCode,
            @RequestParam(required = false, defaultValue = "") String email,
            HttpSession session) {
        SalesOrder order = resolveAuthorizedOrder(orderCode, session);
        if (order == null) {
            return ResponseEntity.status(403).body(ApiResponse.error("Bạn không có quyền truy cập đơn hàng này."));
        }
        if (!documentService.isInvoiceEligible(order)) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Hóa đơn GTGT chỉ phát hành khi đơn đã chuyển khoản/thanh toán xong."));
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

    private SalesOrder resolveAuthorizedOrder(String orderCode, HttpSession session) {
        User currentUser = (session != null) ? (User) session.getAttribute(constant.userInf) : null;
        if (currentUser == null) return null;
        SalesOrder order = orderService.findByOrderCode(orderCode);
        if (order == null) return null;
        Role role = (Role) session.getAttribute(constant.roleName);
        boolean isInternal = role != null && !constant.ROLE_CUSTOMER.equalsIgnoreCase(role.getRoleName());
        boolean isOwner = order.getCustomer() != null && Objects.equals(order.getCustomer().getId(), currentUser.getId());
        return (isOwner || isInternal) ? order : null;
    }

    @GetMapping({"/my-orders", "/my-orders/"})
    public String myOrders(Model model, HttpSession session) {
        User currentUser = (User) session.getAttribute(constant.userInf);
        if (currentUser == null) return "redirect:/login?redirect=/my-orders";

        List<SalesOrder> orders = orderService.findByCustomerId(currentUser.getId());
        long activeCount = 0;
        long completedCount = 0;
        long cancelledCount = 0;
        BigDecimal totalSpent = BigDecimal.ZERO;
        if (orders != null) {
            for (SalesOrder o : orders) {
                if (constant.ORDER_COMPLETED.equals(o.getStatus())) {
                    completedCount++;
                } else if (constant.ORDER_CANCELLED.equals(o.getStatus())) {
                    cancelledCount++;
                } else {
                    activeCount++;
                }
                if (!constant.ORDER_CANCELLED.equals(o.getStatus()) && o.getTotalAmount() != null) {
                    totalSpent = totalSpent.add(o.getTotalAmount());
                }
            }
        }

        model.addAttribute("orders", orders);
        model.addAttribute("orderTotalCount", orders != null ? orders.size() : 0);
        model.addAttribute("orderActiveCount", activeCount);
        model.addAttribute("orderCompletedCount", completedCount);
        model.addAttribute("orderCancelledCount", cancelledCount);
        model.addAttribute("orderTotalSpent", totalSpent);
        if (memberLoyaltyService != null) {
            model.addAttribute("loyaltyProfile", memberLoyaltyService.buildProfile(currentUser.getId(), orders));
        }
        model.addAttribute("activeNav", "orders");
        model.addAttribute("cartCount", cartController.computeTotalQty(cartController.refreshCartItems(session)));
        transferFlash(model, session);
        return "shop/shop-my-orders";
    }

    @GetMapping("/api/shop/notifications")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCustomerNotifications(HttpSession session) {
        User currentUser = (session != null) ? (User) session.getAttribute(constant.userInf) : null;
        Map<String, Object> payload = new LinkedHashMap<>();
        if (currentUser == null) {
            payload.put("authenticated", false);
            payload.put("items", List.of());
            return ResponseEntity.ok(ApiResponse.ok(payload));
        }

        List<SalesOrder> orders = orderService.findByCustomerId(currentUser.getId());
        List<Map<String, Object>> notifItems = new java.util.ArrayList<>();
        if (stockNotifyRequestDAO != null && currentUser.getId() != null) {
            for (var request : stockNotifyRequestDAO.findReady(currentUser.getId(), 5)) {
                notifItems.add(Map.of("id", "stock-" + request.getId(), "type", "shipping",
                        "badge", "Hàng đã về", "title", request.getProductName() + " đã có hàng",
                        "subtitle", "Xem sản phẩm và chọn phiên bản bạn muốn mua.",
                        "time", "Đang còn hàng", "url", "/shop/product/" + request.getProductId()));
            }
        }
        ZoneId vnZone = ZoneId.of("Asia/Ho_Chi_Minh");

        int stockCount = notifItems.size();
        if (serviceTickets != null && currentUser.getId() != null) {
            for (var ticket : serviceTickets.recentUpdates(currentUser.getId())) {
                java.time.Instant updated = ticket.getUpdateDate();
                if (updated == null) continue;
                String response = ticket.getAdminResponse();
                notifItems.add(Map.of(
                        "id", "ticket-" + ticket.getId() + "-" + updated.toEpochMilli(),
                        "type", "service",
                        "badge", ticket.getStatusLabel(),
                        "title", "Phiếu " + ticket.getTicketCode() + " · " + ticket.getServiceTypeLabel(),
                        "subtitle", response == null || response.isBlank()
                                ? "Trạng thái phiếu dịch vụ đã thay đổi." : "Kỹ thuật viên đã phản hồi. Xem nội dung trên phiếu.",
                        "time", updated.atZone(vnZone).format(SENT_FMT),
                        "updatedAt", updated.toEpochMilli(),
                        "url", "/shop/warranty#ticket-" + ticket.getId()));
            }
        }

        if (orders != null) {
            int maxOrders = Math.min(orders.size(), 10);
            for (int i = 0; i < maxOrders; i++) {
                SalesOrder o = orders.get(i);
                if (o == null || o.getOrderCode() == null) continue;
                java.time.Instant ts = o.getUpdateDate() != null ? o.getUpdateDate() : o.getCreateDate();
                String timeText = ts != null ? ZonedDateTime.ofInstant(ts, vnZone).format(SENT_FMT) : "";

                long updatedAt = ts == null ? 0L : ts.toEpochMilli();
                // Ưu tiên thông báo Hóa đơn GTGT khi Admin đã xác nhận thanh toán
                if (constant.PAY_PAID.equals(o.getPaymentStatus()) && !constant.ORDER_CANCELLED.equals(o.getStatus())) {
                    Map<String, Object> inv = new LinkedHashMap<>();
                    inv.put("id", "inv-" + o.getOrderCode());
                    inv.put("type", "invoice");
                    inv.put("icon", "🧾");
                    inv.put("badge", "Hóa đơn GTGT");
                    inv.put("orderCode", o.getOrderCode());
                    inv.put("title", "Đơn " + o.getOrderCode() + " đã xuất Hóa đơn GTGT");
                    inv.put("subtitle", "Thanh toán đã xác nhận — Xem, tải Hóa đơn & Phiếu đơn chuẩn doanh nghiệp ngay.");
                    inv.put("time", timeText);
                    inv.put("updatedAt", updatedAt);
                    inv.put("url", "/my-orders/" + o.getOrderCode() + "/invoice");
                    notifItems.add(inv);
                }

                Map<String, Object> ord = new LinkedHashMap<>();
                ord.put("id", "ord-" + o.getOrderCode() + "-" + o.getStatus() + "-" + o.getPaymentStatus());
                ord.put("orderCode", o.getOrderCode());
                ord.put("time", timeText);
                ord.put("updatedAt", updatedAt);
                ord.put("url", "/my-orders/" + o.getOrderCode());

                if (constant.ORDER_COMPLETED.equals(o.getStatus())) {
                    ord.put("type", "invoice");
                    ord.put("icon", "✅");
                    ord.put("badge", "Hoàn thành");
                    ord.put("title", "Đơn " + o.getOrderCode() + " đã giao thành công");
                    ord.put("subtitle", "Điểm thưởng VIP đã được cộng tự động. Bảo hành điện tử đã kích hoạt.");
                } else if (constant.ORDER_SHIPPING.equals(o.getStatus())) {
                    ord.put("type", "shipping");
                    ord.put("icon", "🚚");
                    ord.put("badge", "Đang giao");
                    ord.put("title", "Đơn " + o.getOrderCode() + " đang trên đường giao đến bạn");
                    ord.put("subtitle", "Vui lòng giữ liên lạc điện thoại để nhận hàng và đồng kiểm nguyên seal.");
                } else if (constant.ORDER_APPROVED.equals(o.getStatus())) {
                    ord.put("type", "shipping");
                    ord.put("icon", "📦");
                    ord.put("badge", "Đã xuất kho");
                    ord.put("title", "Đơn " + o.getOrderCode() + " đã duyệt & xuất kho trung tâm");
                    ord.put("subtitle", "Kiện hàng đã đóng gói chuẩn Apple và đang bàn giao cho đơn vị vận chuyển.");
                } else if (constant.ORDER_CANCELLED.equals(o.getStatus())) {
                    ord.put("type", "danger");
                    ord.put("icon", "✖");
                    ord.put("badge", "Đã hủy");
                    ord.put("title", "Đơn " + o.getOrderCode() + " đã được hủy");
                    ord.put("subtitle", o.getCancelReason() != null && !o.getCancelReason().isBlank()
                            ? "Lý do: " + o.getCancelReason() : "Đơn hàng đã hủy theo yêu cầu.");
                } else if (constant.PAY_AWAITING_CONFIRM.equals(o.getPaymentStatus())) {
                    ord.put("type", "warning");
                    ord.put("icon", "⏳");
                    ord.put("badge", "Chờ xác nhận CK");
                    ord.put("title", "Đã ghi nhận chuyển khoản đơn " + o.getOrderCode());
                    ord.put("subtitle", "Quản trị viên đang đối soát giao dịch VietQR để mở Hóa đơn GTGT.");
                } else {
                    ord.put("type", "warning");
                    ord.put("icon", "🛍");
                    ord.put("badge", "Chờ duyệt");
                    ord.put("title", "Đơn " + o.getOrderCode() + " đã được tiếp nhận");
                    ord.put("subtitle", "Hệ thống đang kiểm tra đơn và chuẩn bị xuất kho Apple VN/A.");
                }
                notifItems.add(ord);
            }
        }

        payload.put("authenticated", true);
        // Stock reminders stay pinned. Merge service and order events by the latest update.
        notifItems.subList(stockCount, notifItems.size()).sort(
                java.util.Comparator.<Map<String, Object>>comparingLong(item -> (long) item.get("updatedAt")).reversed());
        payload.put("items", notifItems.subList(0, Math.min(15, notifItems.size())));
        if (memberLoyaltyService != null) {
            MemberLoyaltyService.MemberLoyaltyProfile lp = memberLoyaltyService.buildProfile(currentUser.getId(), orders);
            Map<String, Object> tierInfo = new LinkedHashMap<>();
            tierInfo.put("tierKey", lp.getTierKey());
            tierInfo.put("tierName", lp.getTierName());
            tierInfo.put("tierIcon", lp.getTierIcon());
            tierInfo.put("availablePoints", lp.getAvailablePoints());
            tierInfo.put("discountPercent", lp.getDiscountPercent());
            payload.put("loyalty", tierInfo);
        }
        return ResponseEntity.ok(ApiResponse.ok(payload));
    }

    /**
     * Endpoint kiểm tra trạng thái thanh toán realtime cho màn hình VietQR (tự reload khi webhook xác nhận PAID).
     */
    @GetMapping("/api/shop/orders/{orderCode}/payment-status")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> getOrderPaymentStatus(
            @PathVariable String orderCode, HttpSession session) {
        SalesOrder order = resolveAuthorizedOrder(orderCode, session);
        if (order == null) {
            return ResponseEntity.status(403).body(ApiResponse.error("Không có quyền xem đơn hàng."));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderCode", order.getOrderCode());
        data.put("status", order.getStatus());
        data.put("paymentStatus", order.getPaymentStatus());
        data.put("paid", constant.PAY_PAID.equals(order.getPaymentStatus()));
        return ResponseEntity.ok(ApiResponse.ok(data));
    }

    /**
     * Webhook nhận biến động số dư tự động từ SePay / Casso / PayOS để tự động xác nhận chuyển khoản VietQR.
     * Cấu hình PAY_WEBHOOK_SECRET trên môi trường production và truyền header X-Webhook-Secret hoặc Authorization: Apikey <secret>.
     */
    @PostMapping("/api/payment/vietqr/webhook")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> handleVietQrWebhook(
            @RequestHeader(value = "X-Webhook-Secret", required = false) String headerSecret,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody(required = false) Map<String, Object> body) {
        if (paymentWebhookSecret == null || paymentWebhookSecret.isBlank()) {
            return ResponseEntity.status(503).body(ApiResponse.error("Webhook VietQR chưa cấu hình PAY_WEBHOOK_SECRET."));
        }
        String supplied = (headerSecret != null && !headerSecret.isBlank())
                ? headerSecret.trim()
                : (authHeader != null ? authHeader.replaceFirst("(?i)^(Bearer|Apikey)\\s+", "").trim() : "");
        if (!paymentWebhookSecret.trim().equals(supplied)) {
            return ResponseEntity.status(401).body(ApiResponse.error("Sai khóa bảo mật Webhook."));
        }
        if (body == null || body.isEmpty()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Dữ liệu webhook trống."));
        }

        String rawContent = String.valueOf(body.getOrDefault("orderCode",
                body.getOrDefault("content", body.getOrDefault("description", ""))));
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("DH-[A-Z0-9\\-]{4,32}", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(rawContent);
        if (!matcher.find()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Không tìm thấy mã đơn DH-... trong nội dung chuyển khoản."));
        }
        String orderCode = matcher.group().toUpperCase(Locale.ROOT);

        Object rawAmount = body.get("transferAmount");
        if (rawAmount == null) rawAmount = body.get("amount");
        BigDecimal paidAmount;
        try {
            paidAmount = rawAmount != null ? new BigDecimal(String.valueOf(rawAmount).replaceAll("[^0-9.]", "")) : BigDecimal.ZERO;
        } catch (NumberFormatException ex) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Số tiền chuyển khoản không hợp lệ."));
        }
        String txRef = String.valueOf(body.getOrDefault("referenceCode", body.getOrDefault("id", "")));

        try {
            SalesOrder confirmed = orderService.confirmOrderPaymentByWebhook(orderCode, paidAmount, txRef);
            if (invoiceEmailService != null && confirmed.getCustomer() != null
                    && confirmed.getCustomer().getEmail() != null && !confirmed.getCustomer().getEmail().isBlank()) {
                try {
                    invoiceEmailService.sendVatInvoiceEmail(confirmed, confirmed.getCustomer().getEmail());
                } catch (Exception mailEx) {
                    log.warn("Auto webhook email dispatch skipped for {}: {}", orderCode, mailEx.getMessage());
                }
            }
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("orderCode", confirmed.getOrderCode());
            data.put("paymentStatus", confirmed.getPaymentStatus());
            return ResponseEntity.ok(ApiResponse.ok("Đã xác nhận thanh toán tự động cho đơn " + confirmed.getOrderCode(), data));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
        }
    }

    @PostMapping("/my-orders/{id}/confirm-transfer")
    public String confirmTransfer(@PathVariable int id, HttpSession session) {
        User currentUser = (User) session.getAttribute(constant.userInf);
        if (currentUser == null) return "redirect:/login?redirect=/my-orders";

        try {
            SalesOrder order = orderService.confirmCustomerTransfer(id, currentUser.getId());
            session.setAttribute(constant.MSG_SUCCESS,
                    "Đã ghi nhận thông báo chuyển khoản cho đơn " + order.getOrderCode()
                            + ". Sau khi quản trị viên xác nhận đã nhận tiền, Phiếu đơn & Hóa đơn GTGT sẽ tự động mở trên web và gửi về Gmail của bạn!");
            return "redirect:/my-orders/" + order.getOrderCode();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
            return "redirect:/my-orders";
        }
    }

    @PostMapping("/my-orders/{id}/reorder")
    public String reorder(@PathVariable int id, HttpSession session) {
        User currentUser = (User) session.getAttribute(constant.userInf);
        if (currentUser == null) return "redirect:/login?redirect=/my-orders";

        SalesOrder order = orderService.findById(id);
        if (order == null) {
            session.setAttribute(constant.MSG_ERROR, "Không tìm thấy đơn hàng cần mua lại.");
            return "redirect:/my-orders";
        }

        Role role = (Role) session.getAttribute(constant.roleName);
        boolean isInternal = role != null && !constant.ROLE_CUSTOMER.equalsIgnoreCase(role.getRoleName());
        boolean isOwner = order.getCustomer() != null && Objects.equals(order.getCustomer().getId(), currentUser.getId());
        if (!isOwner && !isInternal) {
            return "redirect:/access-denied";
        }

        int addedProducts = 0;
        int skippedProducts = 0;
        if (order.getItems() != null) {
            for (inventory.dao.entity.SalesOrderItem item : order.getItems()) {
                int requested = item.getQty() == null ? 0 : Math.max(0, item.getQty());
                int added = item.getProduct() == null || item.getProduct().getId() == null ? 0
                        : cartController.addFromOrderItem(session, item.getProduct().getId(), requested, item.getProductName());
                addedProducts += added;
                skippedProducts += requested - added;
            }
        }

        if (addedProducts == 0) {
            session.setAttribute(constant.MSG_ERROR, "Không thể mua lại đơn " + order.getOrderCode()
                    + ". Vui lòng kiểm tra tồn kho và phiên bản đang có trong giỏ.");
            return "redirect:/my-orders";
        }

        String msg = "Đã thêm " + addedProducts + " sản phẩm từ đơn " + order.getOrderCode() + " vào giỏ theo giá hiện tại.";
        if (skippedProducts > 0) {
            msg += " Bỏ qua " + skippedProducts + " sản phẩm do không đủ hàng, hết suất hoặc khác phiên bản trong giỏ.";
        }
        session.setAttribute(constant.MSG_SUCCESS, msg);
        return "redirect:/cart";
    }

    @PostMapping("/my-orders/{id}/cancel")
    public String cancelMyOrder(@PathVariable int id,
                                @RequestParam(required = false, defaultValue = "Khách hàng thay đổi nhu cầu") String reason,
                                HttpSession session) {
        User currentUser = (User) session.getAttribute(constant.userInf);
        if (currentUser == null) return "redirect:/login?redirect=/my-orders";

        try {
            SalesOrder order = orderService.cancelOrder(id, reason, currentUser.getUserName(), currentUser.getId());
            session.setAttribute(constant.MSG_SUCCESS, "Đã hủy đơn hàng " + order.getOrderCode() + ".");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return "redirect:/my-orders";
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
