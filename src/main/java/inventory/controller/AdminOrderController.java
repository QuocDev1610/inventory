package inventory.controller;

import inventory.dao.entity.SalesOrder;
import inventory.dao.entity.User;
import inventory.model.paging;
import inventory.service.OrderService;
import inventory.utils.constant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;

@Controller
public class AdminOrderController {
    private static final Logger log = LoggerFactory.getLogger(AdminOrderController.class);
    private final OrderService orderService;

    public AdminOrderController(OrderService orderService) {
        this.orderService = orderService;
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
                             @RequestParam(required = false, defaultValue = "ALL") String status) {
        paging paging = new paging(10);
        paging.setCurrentPage(Math.max(1, page));
        model.addAttribute("orders", orderService.findAllAdmin(keyword, status, paging));
        model.addAttribute("stats", orderService.getOrderStats());
        model.addAttribute("paging", paging);
        model.addAttribute("keyword", keyword);
        model.addAttribute("status", status);
        transferFlash(model, session);
        return "order-list";
    }

    @GetMapping("/order/view/{id}")
    public String viewOrder(@PathVariable int id, Model model, HttpSession session) {
        SalesOrder order = orderService.findById(id);
        if (order == null) {
            session.setAttribute(constant.MSG_ERROR, "Không tìm thấy đơn hàng.");
            return "redirect:/order/list/1";
        }
        model.addAttribute("order", order);
        if (constant.PAY_VIETQR.equals(order.getPaymentMethod())) {
            model.addAttribute("vietQr", orderService.buildVietQrInfo(order));
        }
        transferFlash(model, session);
        return "order-detail";
    }

    @PostMapping("/order/approve/{id}")
    public String approveOrder(@PathVariable int id, HttpSession session) {
        String actor = currentUsername(session);
        try {
            SalesOrder order = orderService.approveOrder(id, actor);
            session.setAttribute(constant.MSG_SUCCESS,
                    "Đã duyệt đơn " + order.getOrderCode() + ", tự động trừ tồn kho và tạo phiếu xuất kho!");
        } catch (Exception ex) {
            log.warn("Approve order {} failed: {}", id, ex.getMessage());
            session.setAttribute(constant.MSG_ERROR, "Không thể duyệt & xuất kho: " + ex.getMessage());
        }
        return "redirect:/order/view/" + id;
    }

    @PostMapping("/order/confirm-payment/{id}")
    public String confirmPayment(@PathVariable int id, HttpSession session) {
        try {
            SalesOrder order = orderService.confirmPayment(id, currentUsername(session));
            session.setAttribute(constant.MSG_SUCCESS, "Đã xác nhận thanh toán cho đơn " + order.getOrderCode() + ".");
        } catch (Exception ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return "redirect:/order/view/" + id;
    }

    @PostMapping("/order/shipping/{id}")
    public String markShipping(@PathVariable int id, HttpSession session) {
        try {
            SalesOrder order = orderService.markShipping(id);
            session.setAttribute(constant.MSG_SUCCESS, "Đơn hàng " + order.getOrderCode() + " đã chuyển sang trạng thái Đang giao hàng.");
        } catch (Exception ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return "redirect:/order/view/" + id;
    }

    @PostMapping("/order/complete/{id}")
    public String markCompleted(@PathVariable int id, HttpSession session) {
        try {
            SalesOrder order = orderService.markCompleted(id);
            session.setAttribute(constant.MSG_SUCCESS, "Đã hoàn thành đơn hàng " + order.getOrderCode() + ".");
        } catch (Exception ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return "redirect:/order/view/" + id;
    }

    @PostMapping("/order/cancel/{id}")
    public String cancelOrder(@PathVariable int id,
                              @RequestParam(required = false, defaultValue = "Hủy bởi quản trị viên") String reason,
                              HttpSession session) {
        try {
            SalesOrder order = orderService.cancelOrder(id, reason, currentUsername(session), null);
            session.setAttribute(constant.MSG_SUCCESS,
                    "Đã hủy đơn hàng " + order.getOrderCode() + " (tồn kho & voucher đã được hoàn trả nếu trước đó đã trừ).");
        } catch (Exception ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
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
