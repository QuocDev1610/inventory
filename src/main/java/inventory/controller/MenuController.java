package inventory.controller;

import inventory.dao.MenuDAO;
import inventory.dao.entity.Auth;
import inventory.dao.entity.Menu;
import inventory.dao.entity.Role;
import inventory.dao.entity.User;
import inventory.model.paging;
import inventory.service.MenuService;
import inventory.dao.AuthDAO;
import inventory.service.RoleService;
import java.time.Instant;
import java.util.HashMap;
import inventory.utils.constant;

import org.apache.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import javax.validation.Valid;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Controller
@Transactional
public class MenuController {
        @Autowired
        private MenuService MenuService;

        @Autowired
        private RoleService RoleService;
        @Autowired
        private AuthDAO authDAO;
        private static final Logger logger = Logger.getLogger(inventory.controller.MenuController.class);
        @RequestMapping(value={"/menu/list","/menu/list/"})
        public String redirect(){
            return "redirect:/menu/list/1";

        }
        @RequestMapping(value="/menu/list/{page}")
        public String MenuList(Model model, HttpSession session, @ModelAttribute("searchForm") Menu Menu, @PathVariable("page") int page ) {
            logger.info("Getting Menu list");
            paging paging= new paging(12);
            paging.setCurrentPage(page);
            List<Menu> x=MenuService.getListMenu(paging,Menu);
            List<Role> roles=RoleService.findAll(null,null);
            Collections.sort(roles,(o1,o2) -> o1.getId()-o2.getId());
            for (Menu item : x) {
                TreeMap<Integer, Integer> mapAuth = new TreeMap<>();

                for (Role role : roles) {
                    mapAuth.put(role.getId(), 0);
                }
                for (Object obj : item.getAuths()) {
                    Auth auth = (Auth) obj;
                    mapAuth.put(auth.getRole().getId(), auth.getPermission());
                }
                item.setChildrenMap(mapAuth);
            }

            model.addAttribute("Menus", x);
            model.addAttribute("roles", roles);
            if (session.getAttribute(constant.MSG_SUCCESS) != null) {
                model.addAttribute(constant.MSG_SUCCESS,session.getAttribute(constant.MSG_SUCCESS));
                session.removeAttribute(constant.MSG_SUCCESS);
            } if (session.getAttribute(constant.MSG_ERROR) != null) {
                model.addAttribute(constant.MSG_ERROR,session.getAttribute(constant.MSG_ERROR));
                session.removeAttribute(constant.MSG_ERROR);
            }  model.addAttribute("paging", paging);
            return "Menu-list";
        }
    @PostMapping("/menu/toggle-auth")
    @ResponseBody
    public ResponseEntity<?> toggleAuth(@RequestParam int roleId, @RequestParam int menuId) {
        Role role = RoleService.findRoleById(roleId);
        Menu menu = MenuService.findById(menuId);
        if (role == null || menu == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("success", false, "message", "Không tìm thấy vai trò hoặc menu tương ứng."));
        }
        List<Auth> existing = authDAO.findByRoleAndMenu(roleId, menuId);
        Instant now = Instant.now();
        int newPermission;
        if (existing != null && !existing.isEmpty()) {
            Auth auth = existing.get(0);
            newPermission = Integer.valueOf(1).equals(auth.getPermission()) ? 0 : 1;
            auth.setPermission(newPermission);
            auth.setActiveFlag(1);
            auth.setUpdateDate(now);
            authDAO.update(auth);
        } else {
            newPermission = 1;
            Auth auth = new Auth();
            auth.setRole(role);
            auth.setMenu(menu);
            auth.setPermission(1);
            auth.setActiveFlag(1);
            auth.setCreateDate(now);
            auth.setUpdateDate(now);
            authDAO.save(auth);
        }
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("roleId", roleId);
        result.put("menuId", menuId);
        result.put("permission", newPermission);
        result.put("message", newPermission == 1 ? "Đã cấp quyền truy cập menu." : "Đã thu hồi quyền truy cập menu.");
        return ResponseEntity.ok(result);
    }

    @GetMapping("/menu/change-status/{id}")
    public String change(Model model, @PathVariable int id,HttpSession session) {
        logger.info("Changing Menu status for ID: " + id);
            Menu menu = MenuService.findById( id);
            if (menu != null) {
                menu.setActiveFlag(menu.getActiveFlag() == 1 ? 0 : 1);
                MenuService.changeMenu(menu);
                session.setAttribute(constant.MSG_SUCCESS, "Menu status changed successfully!");
            } else {
                session.setAttribute(constant.MSG_ERROR, "Menu not found!");
            }
        return "redirect:/menu/list";

    }



}
