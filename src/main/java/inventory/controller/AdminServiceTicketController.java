package inventory.controller;

import inventory.dao.entity.ServiceTicket;
import inventory.dao.entity.User;
import inventory.model.paging;
import inventory.service.ServiceTicketService;
import inventory.utils.constant;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;

@Controller
public class AdminServiceTicketController {
    private final ServiceTicketService ticketService;

    public AdminServiceTicketController(ServiceTicketService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping({"/service-ticket/list", "/service-ticket/list/"})
    public String redirectList() {
        return "redirect:/service-ticket/list/1";
    }

    @GetMapping("/service-ticket/list/{page}")
    public String listTickets(Model model,
                              HttpSession session,
                              @PathVariable int page,
                              @RequestParam(required = false, defaultValue = "") String keyword,
                              @RequestParam(required = false, defaultValue = "ALL") String status) {
        paging paging = new paging(10);
        paging.setCurrentPage(Math.max(1, page));
        model.addAttribute("tickets", ticketService.findAllAdmin(keyword, status, paging));
        model.addAttribute("paging", paging);
        model.addAttribute("keyword", keyword);
        model.addAttribute("status", status);
        transferFlash(model, session);
        return "service-ticket-list";
    }

    @GetMapping("/service-ticket/view/{id}")
    public String viewTicket(@PathVariable int id, Model model, HttpSession session) {
        ServiceTicket ticket = ticketService.findById(id);
        if (ticket == null) {
            session.setAttribute(constant.MSG_ERROR, "Không tìm thấy phiếu dịch vụ.");
            return "redirect:/service-ticket/list/1";
        }
        model.addAttribute("ticket", ticket);
        transferFlash(model, session);
        return "service-ticket-detail";
    }

    @PostMapping("/service-ticket/update/{id}")
    public String updateTicket(@PathVariable int id,
                               @RequestParam String status,
                               @RequestParam(required = false, defaultValue = "") String adminResponse,
                               HttpSession session) {
        User currentUser = (session != null) ? (User) session.getAttribute(constant.userInf) : null;
        String handledBy = currentUser != null ? currentUser.getUserName() : "admin";
        try {
            ServiceTicket updated = ticketService.updateByAdmin(id, status, adminResponse, handledBy);
            session.setAttribute(constant.MSG_SUCCESS,
                    "Đã cập nhật phiếu dịch vụ " + updated.getTicketCode() + " (" + updated.getStatusLabel() + ").");
        } catch (IllegalArgumentException ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return "redirect:/service-ticket/list/1";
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
