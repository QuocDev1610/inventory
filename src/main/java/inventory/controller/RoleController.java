package inventory.controller;

import inventory.dao.entity.Role;
import inventory.model.paging;
import inventory.service.RoleService;
import inventory.utils.constant;
import inventory.validate.RoleValiDator;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
public class RoleController {
    private static final Logger log = LoggerFactory.getLogger(RoleController.class);
    private final RoleService roleService;
    private final RoleValiDator roleValidator;

    public RoleController(RoleService roleService, RoleValiDator roleValidator) {
        this.roleService = roleService;
        this.roleValidator = roleValidator;
    }

    @InitBinder
    protected void initBinder(WebDataBinder binder) {
        if (binder.getTarget() != null && binder.getTarget().getClass() == Role.class) {
            binder.addValidators(roleValidator);
        }
    }

    @RequestMapping(value = {"/role/list", "/role/list/"})
    public String redirect() {
        return "redirect:/role/list/1";
    }

    @RequestMapping(value = "/role/list/{page}")
    public String roleList(Model model, HttpSession session,
                           @ModelAttribute("searchForm") Role role,
                           @PathVariable("page") int page) {
        paging paging = new paging(4);
        paging.setCurrentPage(page);
        model.addAttribute("Roles", roleService.findAll(role, paging));
        transferFlashMessages(model, session);
        model.addAttribute("paging", paging);
        return "Role-list";
    }

    @GetMapping("/role/add")
    public String roleAdd(Model model) {
        model.addAttribute("model", new Role());
        model.addAttribute("titleForm", "Thêm Vai trò");
        model.addAttribute("Viewonly", false);
        return "Role-action";
    }

    @GetMapping("/role/edit/{id}")
    public String roleEdit(Model model, @PathVariable int id) {
        Role role = roleService.findRoleById(id);
        if (role == null) return "redirect:/role/list";
        model.addAttribute("titleForm", "Chỉnh sửa Vai trò");
        model.addAttribute("model", role);
        model.addAttribute("Viewonly", false);
        return "Role-action";
    }

    @GetMapping("/role/view/{id}")
    public String roleView(Model model, @PathVariable int id) {
        Role role = roleService.findRoleById(id);
        if (role == null) return "redirect:/role/list";
        model.addAttribute("titleForm", "Chi tiết Vai trò");
        model.addAttribute("model", role);
        model.addAttribute("Viewonly", true);
        return "Role-action";
    }

    @PostMapping("/role/save")
    public String roleSave(Model springModel, @Valid @ModelAttribute("model") Role role,
                           BindingResult bindingResult, HttpSession session) {
        boolean isEdit = role.getId() != null && role.getId() != 0;
        if (bindingResult.hasErrors()) {
            springModel.addAttribute("titleForm", isEdit ? "Chỉnh sửa Vai trò" : "Thêm Vai trò");
            springModel.addAttribute("model", role);
            springModel.addAttribute("Viewonly", false);
            return "Role-action";
        }
        try {
            if (isEdit) {
                roleService.UpdateRole(role);
                session.setAttribute(constant.MSG_SUCCESS, "Cập nhật vai trò thành công!");
            } else {
                roleService.SaveRole(role);
                session.setAttribute(constant.MSG_SUCCESS, "Thêm vai trò thành công!");
            }
        } catch (Exception e) {
            log.error("Error saving role", e);
            session.setAttribute(constant.MSG_ERROR, "Lỗi lưu vai trò: " + e.getMessage());
        }
        return "redirect:/role/list";
    }

    @RequestMapping(value = "/role/delete/{id}", method = {RequestMethod.POST, RequestMethod.GET})
    public String roleDelete(HttpSession session, @PathVariable int id) {
        Role role = roleService.findRoleById(id);
        if (role == null) return "redirect:/role/list";
        try {
            roleService.DeleteRole(role);
            session.setAttribute(constant.MSG_SUCCESS, "Xóa vai trò thành công!");
        } catch (Exception e) {
            log.error("Error deleting role id={}", id, e);
            session.setAttribute(constant.MSG_ERROR, "Lỗi xóa vai trò: " + e.getMessage());
        }
        return "redirect:/role/list";
    }

    @GetMapping("/api/role/check")
    @ResponseBody
    public ResponseEntity<?> checkRole(@RequestParam String code) {
        List<Role> results = roleService.FindByProperty("roleName", code.trim());
        if (results != null && !results.isEmpty()) {
            Role r = results.get(0);
            Map<String, Object> dto = new LinkedHashMap<>();
            dto.put("id", r.getId());
            dto.put("roleName", r.getRoleName());
            dto.put("description", r.getDescription());
            return ResponseEntity.ok(dto);
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("success", false, "message", "Vai trò chưa tồn tại"));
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