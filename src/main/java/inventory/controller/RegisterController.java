package inventory.controller;

import inventory.dao.entity.Role;
import inventory.service.UserService;
import inventory.utils.constant;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import javax.servlet.http.HttpSession;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Controller
public class RegisterController {
    private final UserService userService;

    public RegisterController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/register")
    public String showRegisterForm(Model model,
                                   HttpSession session,
                                   @RequestParam(value = "redirect", required = false) String redirect) {
        if (session != null && session.getAttribute(constant.userInf) != null) {
            Role role = (Role) session.getAttribute(constant.roleName);
            boolean isCustomer = role != null && constant.ROLE_CUSTOMER.equalsIgnoreCase(role.getRoleName());
            return isCustomer ? "redirect:/shop" : "redirect:/dashboard";
        }
        model.addAttribute("redirect", isSafeLocalRedirect(redirect) ? redirect.trim() : "");
        return "shop/register";
    }

    @PostMapping("/register")
    public String processRegister(@RequestParam String userName,
                                  @RequestParam String name,
                                  @RequestParam(required = false, defaultValue = "") String email,
                                  @RequestParam String password,
                                  @RequestParam String confirmPassword,
                                  @RequestParam(value = "redirect", required = false) String redirect,
                                  Model model,
                                  HttpSession session) {
        String safeRedirect = isSafeLocalRedirect(redirect) ? redirect.trim() : "";
        model.addAttribute("userName", userName != null ? userName.trim() : "");
        model.addAttribute("name", name != null ? name.trim() : "");
        model.addAttribute("email", email != null ? email.trim() : "");
        model.addAttribute("redirect", safeRedirect);

        if (password == null || !password.equals(confirmPassword)) {
            model.addAttribute(constant.MSG_ERROR, "Mật khẩu xác nhận không trùng khớp.");
            return "shop/register";
        }

        try {
            userService.registerCustomer(userName, name, email, password);
            session.setAttribute(constant.MSG_SUCCESS, "Đăng ký tài khoản thành công! Vui lòng đăng nhập để mua sắm.");
            if (!safeRedirect.isEmpty()) {
                return "redirect:/login?redirect=" + URLEncoder.encode(safeRedirect, StandardCharsets.UTF_8);
            }
            return "redirect:/login";
        } catch (IllegalArgumentException ex) {
            model.addAttribute(constant.MSG_ERROR, ex.getMessage());
            return "shop/register";
        }
    }

    private boolean isSafeLocalRedirect(String url) {
        if (url == null || url.isBlank()) return false;
        String trimmed = url.trim();
        if (!trimmed.startsWith("/") || trimmed.startsWith("//")) return false;
        if (trimmed.contains("://") || trimmed.contains("\r") || trimmed.contains("\n")) return false;
        return !trimmed.equals("/login") && !trimmed.equals("/logout") && !trimmed.equals("/register");
    }
}
