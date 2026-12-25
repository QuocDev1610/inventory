package inventory.controller;

import inventory.dao.entity.Role;
import inventory.dao.entity.ServiceTicket;
import inventory.dao.entity.User;
import inventory.service.ServiceTicketService;
import inventory.service.ShopCatalogService;
import inventory.utils.constant;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import javax.servlet.http.HttpSession;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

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

    @GetMapping("/w/{orderCode}/{token}")
    public String shortWarrantyQrRedirect(@PathVariable String orderCode,
                                          @PathVariable String token) {
        return "redirect:/shop/warranty/lookup?orderCode="
                + URLEncoder.encode(orderCode != null ? orderCode.trim().toUpperCase() : "", StandardCharsets.UTF_8)
                + "&token=" + URLEncoder.encode(token != null ? token.trim() : "", StandardCharsets.UTF_8)
                + "&scanned=true";
    }

    @GetMapping({"/shop/warranty", "/shop/warranty/lookup"})
    public String warrantyCenter(Model model,
                                 HttpSession session,
                                 @RequestParam(required = false, defaultValue = "") String orderCode,
                                 @RequestParam(required = false, defaultValue = "") String phone,
                                 @RequestParam(required = false, defaultValue = "") String token,
                                 @RequestParam(required = false, defaultValue = "false") boolean scanned,
                                 @RequestParam(required = false) Integer productId) {
        User currentUser = (session != null) ? (User) session.getAttribute(constant.userInf) : null;
        Role role = (session != null) ? (Role) session.getAttribute(constant.roleName) : null;
        boolean isInternalStaff = currentUser != null && role != null
                && !constant.ROLE_CUSTOMER.equalsIgnoreCase(role.getRoleName());

        String effectivePhone = phone;
        if (!orderCode.isBlank()) {
            ServiceTicketService.WarrantyLookupResult result = ticketService.lookupWarrantySmart(
                    orderCode, phone, token,
                    currentUser != null ? currentUser.getId() : null,
                    isInternalStaff
            );
            model.addAttribute("lookupResult", result);
            if (result.getOrder() != null && effectivePhone.isBlank()) {
                if (isInternalStaff || "OWNER".equals(result.getAuthSource())) {
                    effectivePhone = result.getOrder().getReceiverPhone() != null ? result.getOrder().getReceiverPhone() : "";
                }
            }
        }

        if (currentUser != null) {
            model.addAttribute("myTickets", ticketService.findByUserId(currentUser.getId()));
            model.addAttribute("defaultCustomerName", currentUser.getName());
        } else {
            model.addAttribute("myTickets", List.of());
            model.addAttribute("defaultCustomerName", "");
        }

        model.addAttribute("products", catalogService.browseProducts("", null, "default"));
        model.addAttribute("lookupOrderCode", orderCode.trim().toUpperCase());
        model.addAttribute("lookupPhone", effectivePhone);
        model.addAttribute("lookupScanned", scanned || !token.isBlank());
        model.addAttribute("isInternalStaff", isInternalStaff);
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
                                       HttpSession session, RedirectAttributes flash) {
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
            return "redirect:/shop/warranty#ticket-" + created.getId();
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("ticketError", ex.getMessage());
            flash.addFlashAttribute("ticketDraft", Map.of("orderCode", orderCode, "serviceType", serviceType,
                    "customerName", customerName, "customerPhone", customerPhone, "serialNumber", serialNumber,
                    "issueDescription", issueDescription, "productId", productId == null ? 0 : productId));
            return "redirect:/shop/warranty#shopWarrantyTicketForm";
        }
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
