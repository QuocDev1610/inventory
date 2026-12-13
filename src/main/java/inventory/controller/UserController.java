package inventory.controller;

import inventory.dao.entity.Role;
import inventory.dao.entity.User;
import inventory.dao.entity.UserRole;
import inventory.model.paging;
import inventory.service.RoleService;
import inventory.service.UserService;
import inventory.utils.constant;
import inventory.validate.UserValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import javax.validation.Valid;
import java.util.*;

@Controller
public class UserController {
    private static final Logger log = LoggerFactory.getLogger(UserController.class);

    private final UserService userService;
    private final RoleService roleService;
    private final UserValidator userValidator;

    public UserController(UserService userService, RoleService roleService, UserValidator userValidator) {
        this.userService = userService;
        this.roleService = roleService;
        this.userValidator = userValidator;
    }

    @InitBinder
    protected void initBinder(WebDataBinder binder) {
        if (binder.getTarget() != null && binder.getTarget().getClass() == User.class) {
            binder.addValidators(userValidator);
        }
    }

    @RequestMapping(value = {"/user/list", "/user/list/"})
    public String redirect() {
        return "redirect:/user/list/1";
    }

    @RequestMapping(value = "/user/list/{page}")
    public String userList(Model model, HttpSession session,
                           @ModelAttribute("searchForm") User user,
                           @PathVariable("page") int page) {
        paging paging = new paging(4);
        paging.setCurrentPage(page);
        List<User> users = userService.findAll(user, paging);
        for (User u : users) {
            if (u.getUserRoles() != null && !u.getUserRoles().isEmpty()) {
                UserRole ur = u.getUserRoles().iterator().next();
                u.setNameRole(ur.getRole().getRoleName());
                u.setDescriptionRole(ur.getRole().getDescription());
            } else {
                u.setNameRole("Chưa phân quyền");
                u.setDescriptionRole("");
            }
        }
        model.addAttribute("users", users);
        transferFlashMessages(model, session);
        model.addAttribute("paging", paging);
        return "User-list";
    }

    @GetMapping("/user/add")
    public String userAdd(Model model) {
        model.addAttribute("model", new User());
        model.addAttribute("mapRole", mapRoles());
        model.addAttribute("titleForm", "Thêm Người dùng");
        model.addAttribute("Viewonly", false);
        model.addAttribute("editMode", false);
        return "User-action";
    }

    @GetMapping("/user/edit/{id}")
    public String userEdit(Model model, @PathVariable int id) {
        User user = userService.findById(id);
        if (user == null) {
            return "redirect:/user/list";
        }
        // Nạp sẵn roleID hiện tại để dropdown Role tự chọn đúng
        if (user.getUserRoles() != null && !user.getUserRoles().isEmpty()) {
            user.setRoleID(user.getUserRoles().iterator().next().getRole().getId());
        }
        model.addAttribute("titleForm", "Chỉnh sửa Người dùng");
        model.addAttribute("mapRole", mapRoles());
        model.addAttribute("model", user);
        model.addAttribute("Viewonly", false);
        model.addAttribute("editMode", true);
        return "User-action";
    }

    @GetMapping("/user/view/{id}")
    public String userView(Model model, @PathVariable int id) {
        User user = userService.findById(id);
        if (user == null) {
            return "redirect:/user/list";
        }
        if (user.getUserRoles() != null && !user.getUserRoles().isEmpty()) {
            user.setRoleID(user.getUserRoles().iterator().next().getRole().getId());
        }
        model.addAttribute("titleForm", "Chi tiết Người dùng");
        model.addAttribute("mapRole", mapRoles());
        model.addAttribute("model", user);
        model.addAttribute("Viewonly", true);
        model.addAttribute("editMode", true);
        return "User-action";
    }

    @PostMapping("/user/save")
    public String userSave(Model springModel, @Valid @ModelAttribute("model") User user,
                           BindingResult bindingResult, HttpSession session) {
        boolean isEdit = user.getId() != null && user.getId() != 0;
        if (bindingResult.hasErrors()) {
            springModel.addAttribute("titleForm", isEdit ? "Chỉnh sửa Người dùng" : "Thêm Người dùng");
            springModel.addAttribute("mapRole", mapRoles());
            springModel.addAttribute("model", user);
            springModel.addAttribute("Viewonly", false);
            springModel.addAttribute("editMode", isEdit); // ĐÃ BỔ SUNG tránh crash Thymeleaf
            return "User-action";
        }

        try {
            if (isEdit) {
                userService.UpdateUser(user);
                session.setAttribute(constant.MSG_SUCCESS, "Cập nhật người dùng thành công!");
            } else {
                userService.SaveUser(user);
                session.setAttribute(constant.MSG_SUCCESS, "Thêm người dùng thành công!");
            }
        } catch (Exception e) {
            log.error("Error saving user", e);
            session.setAttribute(constant.MSG_ERROR, "Lỗi lưu người dùng: " + e.getMessage());
        }
        return "redirect:/user/list";
    }

    @RequestMapping(value = "/user/delete/{id}", method = {RequestMethod.POST, RequestMethod.GET})
    public String userDelete(HttpSession session, @PathVariable int id) {
        User user = userService.findById(id);
        if (user == null) {
            return "redirect:/user/list";
        }
        User currentSessionUser = (User) session.getAttribute(constant.userInf);
        if (currentSessionUser != null && Objects.equals(currentSessionUser.getId(), user.getId())) {
            session.setAttribute(constant.MSG_ERROR, "Không thể tự xóa tài khoản đang đăng nhập!");
            return "redirect:/user/list";
        }
        if ("admin".equalsIgnoreCase(user.getUserName())) {
            session.setAttribute(constant.MSG_ERROR, "Không thể xóa tài khoản quản trị gốc (admin).");
            return "redirect:/user/list";
        }
        try {
            userService.DeleteUser(user);
            session.setAttribute(constant.MSG_SUCCESS, "Xóa người dùng thành công!");
        } catch (Exception e) {
            log.error("Error deleting user id={}", id, e);
            session.setAttribute(constant.MSG_ERROR, "Lỗi xóa người dùng: " + e.getMessage());
        }
        return "redirect:/user/list";
    }

    @GetMapping("/api/user/check")
    @ResponseBody
    public ResponseEntity<?> checkUser(@RequestParam String code) {
        // ĐÃ SỬA: đúng tên field "userName" & chỉ trả DTO an toàn (không lộ password)
        List<User> results = userService.FindByProperty("userName", code.trim());
        if (results != null && !results.isEmpty()) {
            User u = results.get(0);
            Map<String, Object> dto = new LinkedHashMap<>();
            dto.put("id", u.getId());
            dto.put("userName", u.getUserName());
            dto.put("name", u.getName());
            dto.put("email", u.getEmail());
            if (u.getUserRoles() != null && !u.getUserRoles().isEmpty()) {
                dto.put("roleID", u.getUserRoles().iterator().next().getRole().getId());
            }
            return ResponseEntity.ok(dto);
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("success", false, "message", "Tên đăng nhập chưa tồn tại"));
    }

    // ĐÃ SỬA: lấy danh sách Role trực tiếp từ RoleService (đúng role.getId())
    private Map<String, String> mapRoles() {
        List<Role> roles = roleService.findAll(null, null);
        Map<String, String> map = new LinkedHashMap<>();
        for (Role role : roles) {
            map.put(String.valueOf(role.getId()), role.getRoleName());
        }
        return map;
    }

    private void transferFlashMessages(Model model, HttpSession session) {
        if (session.getAttribute(constant.MSG_SUCCESS) != null) {
            model.addAttribute(constant.MSG_SUCCESS, session.getAttribute(constant.MSG_SUCCESS));
            session.removeAttribute(constant.MSG_SUCCESS);
        }
        if (session.getAttribute(constant.MSG_ERROR) != null) {
            model.addAttribute(constant.MSG_ERROR, session.getAttribute(constant.MSG_ERROR));
            session.removeAttribute(constant.MSG_ERROR);
        }
    }
}