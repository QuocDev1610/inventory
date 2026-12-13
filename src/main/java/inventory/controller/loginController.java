package inventory.controller;

import inventory.dao.entity.Auth;
import inventory.dao.entity.Menu;
import inventory.dao.entity.Role;
import inventory.dao.entity.User;
import inventory.dao.entity.UserRole;
import inventory.service.UserService;
import inventory.utils.constant;
import inventory.validate.loginValidator;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import javax.validation.Valid;
import java.util.*;

@Controller
public class loginController {
    private final UserService userService;
    private final loginValidator loginValidator;
    private final CartController cartController;

    @org.springframework.beans.factory.annotation.Value("${app.demo.enabled:true}")
    private boolean demoMode = true;

    @org.springframework.beans.factory.annotation.Autowired
    public loginController(UserService userService,
                           loginValidator loginValidator,
                           @org.springframework.beans.factory.annotation.Autowired(required = false) CartController cartController) {
        this.userService = userService;
        this.loginValidator = loginValidator;
        this.cartController = cartController;
    }

    public loginController(UserService userService, loginValidator loginValidator) {
        this(userService, loginValidator, null);
    }

    @InitBinder
    public void initBinder(WebDataBinder binder) {
        if (binder.getTarget() != null && binder.getTarget().getClass() == User.class) {
            binder.setValidator(loginValidator);
        }
    }

    @GetMapping("/login")
    public String showLoginForm(Model model,
                                HttpSession session,
                                @RequestParam(value = "redirect", required = false) String redirect) {
        if (session != null && session.getAttribute(constant.userInf) != null) {
            Role role = (Role) session.getAttribute(constant.roleName);
            boolean isCustomer = role != null && constant.ROLE_CUSTOMER.equalsIgnoreCase(role.getRoleName());
            if (isCustomer) {
                return "redirect:" + (isSafeCustomerRedirect(redirect) ? redirect.trim() : "/shop");
            }
            return "redirect:" + (isSafeLocalRedirect(redirect) ? redirect.trim() : "/dashboard");
        }
        model.addAttribute("user", new User());
        model.addAttribute("demoMode", demoMode);
        if (isSafeLocalRedirect(redirect)) {
            model.addAttribute("redirect", redirect.trim());
        }
        if (session != null) {
            Object success = session.getAttribute(constant.MSG_SUCCESS);
            if (success != null) {
                model.addAttribute(constant.MSG_SUCCESS, success);
                session.removeAttribute(constant.MSG_SUCCESS);
            }
        }
        return "login";
    }

    @Transactional
    @PostMapping("/login")
    public String processLogin(@Valid @ModelAttribute("user") User user,
                               BindingResult bindingResult,
                               @RequestParam(value = "redirect", required = false) String redirect,
                               Model model,
                               HttpServletRequest request) {
        model.addAttribute("demoMode", demoMode);
        if (isSafeLocalRedirect(redirect)) {
            model.addAttribute("redirect", redirect.trim());
        }
        if (bindingResult.hasErrors()) {
            return "login";
        }

        List<User> users = userService.FindByProperty("userName", user.getUserName().trim());
        if (users == null || users.isEmpty()) {
            bindingResult.rejectValue("password", "login.invalid", "Tài khoản hoặc mật khẩu không chính xác.");
            return "login";
        }

        User userInDb = users.get(0);
        Set<UserRole> roles = userInDb.getUserRoles();

        Map<Integer, Menu> parentMap = new LinkedHashMap<>();
        Map<Integer, Menu> childMap = new LinkedHashMap<>();
        Set<String> allowedUrls = new HashSet<>();
        Set<String> deniedUrls = new HashSet<>();
        Role primaryRole = null;

        if (roles != null) {
            for (UserRole ur : roles) {
                if (ur.getActiveFlag() != null && ur.getActiveFlag() == 0) continue;
                Role role = ur.getRole();
                if (role == null || (role.getActiveFlag() != null && role.getActiveFlag() == 0)) continue;
                if (primaryRole == null) primaryRole = role;

                if (role.getAuths() != null) {
                    for (Auth auth : role.getAuths()) {
                        Menu menu = auth.getMenu();
                        if (menu == null || menu.getActiveFlag() == null || menu.getActiveFlag() == 0) continue;
                        if (auth.getActiveFlag() == null || auth.getActiveFlag() == 0) continue;

                        if (menu.getUrl() != null && !menu.getUrl().isBlank()) {
                            if (Integer.valueOf(1).equals(auth.getPermission())) {
                                allowedUrls.add(menu.getUrl().trim());
                            } else {
                                deniedUrls.add(menu.getUrl().trim());
                            }
                        }

                        boolean showInSidebar = menu.getOrderIndex() != null
                                && menu.getOrderIndex() != -1
                                && Integer.valueOf(1).equals(auth.getPermission());
                        if (showInSidebar) {
                            menu.setIdMenu(menu.getUrl().replace("/", "") + "Id");
                            if (menu.getParentId() != null && menu.getParentId() == 0) {
                                parentMap.putIfAbsent(menu.getId(), menu);
                            } else {
                                childMap.putIfAbsent(menu.getId(), menu);
                            }
                        }
                    }
                }
            }
        }

        List<Menu> menuList = new ArrayList<>(parentMap.values());
        List<Menu> menuChildList = new ArrayList<>(childMap.values());
        menuList.sort(Comparator.comparing(Menu::getOrderIndex, Comparator.nullsLast(Integer::compareTo)));
        menuChildList.sort(Comparator.comparing(Menu::getOrderIndex, Comparator.nullsLast(Integer::compareTo)));

        for (Menu parent : menuList) {
            List<Menu> children = new ArrayList<>();
            for (Menu child : menuChildList) {
                if (Objects.equals(child.getParentId(), parent.getId())) {
                    children.add(child);
                }
            }
            parent.setChildren(children);
        }

        // Bảo toàn giỏ hàng & mã giảm giá khách vãng lai qua quá trình tái tạo Session (chống Session Fixation)
        HttpSession oldSession = request.getSession(false);
        Object preservedCart = (oldSession != null) ? oldSession.getAttribute(constant.CART_SESSION) : null;
        Object preservedVoucher = (oldSession != null) ? oldSession.getAttribute(constant.APPLIED_VOUCHER_SESSION) : null;
        if (oldSession != null) {
            oldSession.invalidate();
        }

        HttpSession newSession = request.getSession(true);
        newSession.setAttribute(constant.roleName, primaryRole);
        newSession.setAttribute(constant.MENU_SEASION, menuList);
        newSession.setAttribute(constant.ALLOWED_URLS, allowedUrls);
        newSession.setAttribute(constant.DENIED_URLS, deniedUrls);
        newSession.setAttribute(constant.userInf, userInDb);
        newSession.setAttribute("SHOP_LOGIN_EPOCH", String.valueOf(System.currentTimeMillis()));

        if (cartController != null) {
            cartController.hydrateUserCartOnLogin(newSession, userInDb, preservedCart, preservedVoucher);
        } else {
            if (preservedCart != null) {
                newSession.setAttribute(constant.CART_SESSION, preservedCart);
            }
            if (preservedVoucher != null) {
                newSession.setAttribute(constant.APPLIED_VOUCHER_SESSION, preservedVoucher);
            }
        }

        boolean isCustomer = primaryRole != null && constant.ROLE_CUSTOMER.equalsIgnoreCase(primaryRole.getRoleName());
        if (isCustomer) {
            if (isSafeCustomerRedirect(redirect)) {
                return "redirect:" + redirect;
            }
            return "redirect:/shop";
        }

        if (isSafeLocalRedirect(redirect)) {
            return "redirect:" + redirect;
        }
        return "redirect:/dashboard";
    }

    @GetMapping("/access-denied")
    public String accessDenied() {
        return "access-denied";
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        if (session != null) {
            if (cartController != null) {
                cartController.saveAndReleaseHoldsOnLogout(session);
            }
            session.invalidate();
        }
        return "redirect:/shop";
    }

    private boolean isSafeLocalRedirect(String url) {
        if (url == null || url.isBlank()) return false;
        String trimmed = url.trim();
        if (!trimmed.startsWith("/") || trimmed.startsWith("//")) return false;
        if (trimmed.contains("://") || trimmed.contains("\r") || trimmed.contains("\n")) return false;
        return !trimmed.equals("/login") && !trimmed.equals("/logout") && !trimmed.equals("/register");
    }

    private boolean isSafeCustomerRedirect(String url) {
        if (!isSafeLocalRedirect(url)) return false;
        String t = url.trim();
        return t.startsWith("/shop") || t.startsWith("/cart")
                || t.startsWith("/checkout") || t.startsWith("/my-orders")
                || t.startsWith("/profile");
    }
}
