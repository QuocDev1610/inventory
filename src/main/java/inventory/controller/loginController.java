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

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import javax.validation.Valid;
import java.util.*;

@Controller
public class loginController {
    private final UserService userService;
    private final loginValidator loginValidator;

    public loginController(UserService userService, loginValidator loginValidator) {
        this.userService = userService;
        this.loginValidator = loginValidator;
    }

    @InitBinder  // tự động chạy hàm này trc
    public void initBinder(WebDataBinder binder) {
        if (binder.getTarget() != null && binder.getTarget().getClass() == User.class) {
            binder.setValidator(loginValidator);
        }
    }

    @GetMapping("/login")
    public String showLoginForm(Model model) {
        model.addAttribute("user", new User());
        return "login";
    }

    @Transactional(readOnly = true)
    @PostMapping("/login")
    public String processLogin(@Valid @ModelAttribute("user") User user,
                               BindingResult bindingResult,
                               HttpServletRequest request) {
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

        HttpSession oldSession = request.getSession(false);
        if (oldSession != null) {
            oldSession.invalidate();
        }
        HttpSession newSession = request.getSession(true);
        newSession.setAttribute(constant.roleName, primaryRole);
        newSession.setAttribute(constant.MENU_SEASION, menuList);
        newSession.setAttribute(constant.ALLOWED_URLS, allowedUrls);
        newSession.setAttribute(constant.DENIED_URLS, deniedUrls);
        newSession.setAttribute(constant.userInf, userInDb);

        return "redirect:/dashboard";
    }

    @GetMapping("/access-denied")
    public String accessDenied() {
        return "access-denied";
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/login";
    }
}