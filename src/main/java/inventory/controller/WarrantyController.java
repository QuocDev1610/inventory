package inventory.controller;

import inventory.dao.entity.ServiceTicket;
import inventory.dao.entity.User;
import inventory.service.ServiceTicketService;
import inventory.service.ShopCatalogService;
import inventory.utils.constant;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import javax.servlet.http.HttpSession;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Controller
public class WarrantyController {
    private final ServiceTicketService ticketService;
    private final ShopCatalogService catalogService;
    private final CartController cartController;

    public WarrantyController(ServiceTicketService ticketService,
                              ShopCatalogService catalogService,
                              CartController cartController) {
        this.ticketService = ticketService;
        this.catalogService = catalogService;
        this.cartController = cartController;
    }

    @GetMapping({"/shop/warranty", "/shop/warranty/lookup"})
    public String warrantyCenter(Model model,
                                 HttpSession session,
                                 @RequestParam(required = false, defaultValue = "") String orderCode,
                                 @RequestParam(required = false, defaultValue = "") String phone,
                                 @RequestParam(required = false) Integer productId) {
        if (!orderCode.isBlank() && !phone.isBlank()) {
            model.addAttribute("lookupResult", ticketService.lookupWarranty(orderCode, phone));
        }

        User currentUser = (session != null) ? (User) session.getAttribute(constant.userInf) : null;
        if (currentUser != null) {
            model.addAttribute("myTickets", ticketService.findByUserId(currentUser.getId()));
            model.addAttribute("defaultCustomerName", currentUser.getName());
        } else {
            model.addAttribute("myTickets", List.of());
            model.addAttribute("defaultCustomerName", "");
        }

        model.addAttribute("products", catalogService.browseProducts("", null, "default"));
        model.addAttribute("lookupOrderCode", orderCode);
        model.addAttribute("lookupPhone", phone);
        model.addAttribute("prefillProductId", productId);
        model.addAttribute("activeNav", "warranty");
        model.addAttribute("cartCount", cartController.computeTotalQty(cartController.refreshCartItems(session)));
        transferFlash(model, session);
        return "shop/shop-warranty";
    }

    @PostMapping("/shop/warranty/submit")
    public String submitWarrantyTicket(@RequestParam(required = false, defaultValue = "") String orderCode,
                                       @RequestParam(required = false) Integer productId,
                                       @RequestParam(defaultValue = "WARRANTY") String serviceType,
                                       @RequestParam String customerName,
                                       @RequestParam String customerPhone,
                                       @RequestParam(required = false, defaultValue = "") String serialNumber,
                                       @RequestParam String issueDescription,
                                       HttpSession session) {
        User currentUser = (session != null) ? (User) session.getAttribute(constant.userInf) : null;
        if (currentUser == null) {
            return "redirect:/login?redirect=" + URLEncoder.encode("/shop/warranty", StandardCharsets.UTF_8);
        }

        try {
            ServiceTicket created = ticketService.submitTicket(
                    currentUser.getId(),
                    orderCode,
                    productId,
                    serviceType,
                    customerName,
                    customerPhone,
                    serialNumber,
                    issueDescription
            );
            session.setAttribute(constant.MSG_SUCCESS,
                    "Đã tiếp nhận yêu cầu dịch vụ mã " + created.getTicketCode() + ". Kỹ thuật viên sẽ phản hồi sớm nhất!");
        } catch (IllegalArgumentException ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return "redirect:/shop/warranty";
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
