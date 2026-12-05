package inventory.controller;

import inventory.dao.entity.Role;
import inventory.dao.entity.SalesOrder;
import inventory.dao.entity.User;
import inventory.model.ShopCartItem;
import inventory.service.OrderService;
import inventory.service.VoucherService;
import inventory.utils.constant;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

@Controller
public class CustomerOrderController {
    private final OrderService orderService;
    private final CartController cartController;
    private final VoucherService voucherService;

    public CustomerOrderController(OrderService orderService,
                                   CartController cartController,
                                   VoucherService voucherService) {
        this.orderService = orderService;
        this.cartController = cartController;
        this.voucherService = voucherService;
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
            VoucherService.VoucherValidationResult vr = voucherService.validateForOrder(appliedCode, subtotal);
            if (vr.isValid()) {
                discount = vr.getDiscountAmount();
                appliedCode = vr.getVoucher().getCode();
            } else {
                session.removeAttribute(constant.APPLIED_VOUCHER_SESSION);
                appliedCode = "";
            }
        }

        BigDecimal flashSavings = cartController.computeFlashSavings(items);
        model.addAttribute("cartItems", items);
        model.addAttribute("subtotal", subtotal);
        model.addAttribute("discountAmount", discount);
        model.addAttribute("flashSavings", flashSavings);
        model.addAttribute("totalSavings", flashSavings.add(discount));
        model.addAttribute("finalTotal", subtotal.subtract(discount).max(BigDecimal.ZERO));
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
                                 @RequestParam String receiverPhone,
                                 @RequestParam String shippingAddress,
                                 @RequestParam(required = false, defaultValue = "") String note,
                                 @RequestParam(defaultValue = "COD") String paymentMethod,
                                 @RequestParam(required = false, defaultValue = "") String voucherCode,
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
            SalesOrder created = orderService.placeOrder(
                    currentUser.getId(),
                    items,
                    receiverName,
                    receiverPhone,
                    shippingAddress,
                    note,
                    paymentMethod,
                    voucherCode
            );
            session.removeAttribute(constant.CART_SESSION);
            session.removeAttribute(constant.APPLIED_VOUCHER_SESSION);
            session.setAttribute(constant.MSG_SUCCESS, "Đặt hàng thành công! Mã đơn của bạn là " + created.getOrderCode());
            return "redirect:/shop/order-success/" + created.getOrderCode();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            BigDecimal subtotal = cartController.computeSubtotal(items);
            BigDecimal flashSavings = cartController.computeFlashSavings(items);
            model.addAttribute(constant.MSG_ERROR, ex.getMessage());
            model.addAttribute("cartItems", items);
            model.addAttribute("subtotal", subtotal);
            model.addAttribute("discountAmount", BigDecimal.ZERO);
            model.addAttribute("flashSavings", flashSavings);
            model.addAttribute("totalSavings", flashSavings);
            model.addAttribute("finalTotal", subtotal);
            model.addAttribute("cartCount", cartController.computeTotalQty(items));
            model.addAttribute("activeNav", "cart");
            model.addAttribute("vouchers", voucherService.findActivePublicVouchers());
            model.addAttribute("receiverName", receiverName);
            model.addAttribute("receiverPhone", receiverPhone);
            model.addAttribute("shippingAddress", shippingAddress);
            model.addAttribute("note", note);
            model.addAttribute("paymentMethod", paymentMethod);
            model.addAttribute("voucherCode", voucherCode);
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
        if (constant.PAY_VIETQR.equals(order.getPaymentMethod())) {
            model.addAttribute("vietQr", orderService.buildVietQrInfo(order));
        }
        model.addAttribute("activeNav", "orders");
        model.addAttribute("cartCount", cartController.computeTotalQty(cartController.refreshCartItems(session)));
        transferFlash(model, session);
        return "shop/shop-order-success";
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
        model.addAttribute("activeNav", "orders");
        model.addAttribute("cartCount", cartController.computeTotalQty(cartController.refreshCartItems(session)));
        transferFlash(model, session);
        return "shop/shop-my-orders";
    }

    @PostMapping("/my-orders/{id}/confirm-transfer")
    public String confirmTransfer(@PathVariable int id, HttpSession session) {
        User currentUser = (User) session.getAttribute(constant.userInf);
        if (currentUser == null) return "redirect:/login?redirect=/my-orders";

        try {
            SalesOrder order = orderService.confirmCustomerTransfer(id, currentUser.getId());
            session.setAttribute(constant.MSG_SUCCESS, "Đã ghi nhận thông báo chuyển khoản. Nhân viên cửa hàng sẽ xác nhận trong ít phút!");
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
            for (inventory.dao.entity.SalesOrderItem it : order.getItems()) {
                if (it.getProduct() != null && it.getProduct().getId() != null) {
                    int added = cartController.addFromOrderItem(session, it.getProduct().getId(), it.getQty());
                    if (added > 0) {
                        addedProducts++;
                    } else {
                        skippedProducts++;
                    }
                }
            }
        }

        if (addedProducts == 0) {
            session.setAttribute(constant.MSG_ERROR, "Các sản phẩm trong đơn " + order.getOrderCode() + " hiện đã hết hàng hoặc vượt giới hạn tồn kho.");
            return "redirect:/my-orders";
        }

        String msg = "Đã thêm lại " + addedProducts + " sản phẩm từ đơn " + order.getOrderCode() + " vào giỏ hàng!";
        if (skippedProducts > 0) {
            msg += " (" + skippedProducts + " sản phẩm đã hết hàng nên được bỏ qua).";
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
