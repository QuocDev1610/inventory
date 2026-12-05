package inventory.controller;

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
                                   @RequestParam(value = "redirect", required = false) String redirect) {
        model.addAttribute("redirect", redirect != null ? redirect : "");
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
        model.addAttribute("userName", userName);
        model.addAttribute("name", name);
        model.addAttribute("email", email);
        model.addAttribute("redirect", redirect != null ? redirect : "");

        if (password == null || !password.equals(confirmPassword)) {
            model.addAttribute(constant.MSG_ERROR, "Mật khẩu xác nhận không trùng khớp.");
            return "shop/register";
        }

        try {
            userService.registerCustomer(userName, name, email, password);
            session.setAttribute(constant.MSG_SUCCESS, "Đăng ký tài khoản thành công! Vui lòng đăng nhập để mua sắm.");
            if (redirect != null && redirect.startsWith("/") && !redirect.startsWith("//")) {
                return "redirect:/login?redirect=" + URLEncoder.encode(redirect, StandardCharsets.UTF_8);
            }
            return "redirect:/login";
        } catch (IllegalArgumentException ex) {
            model.addAttribute(constant.MSG_ERROR, ex.getMessage());
            return "shop/register";
        }
    }
}
