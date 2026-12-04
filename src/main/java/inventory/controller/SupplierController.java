package inventory.controller;

import inventory.dao.entity.Supplier;
import inventory.model.paging;
import inventory.service.SupplierService;
import inventory.utils.constant;
import inventory.validate.SupplierValidator;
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
public class SupplierController {
    private static final Logger log = LoggerFactory.getLogger(SupplierController.class);
    private final SupplierService supplierService;
    private final SupplierValidator supplierValidator;

    public SupplierController(SupplierService supplierService, SupplierValidator supplierValidator) {
        this.supplierService = supplierService;
        this.supplierValidator = supplierValidator;
    }

    @InitBinder
    protected void initBinder(WebDataBinder binder) {
        if (binder.getTarget() != null && binder.getTarget().getClass() == Supplier.class) {
            binder.addValidators(supplierValidator);
        }
    }

    @RequestMapping({"/supplier/list", "/supplier/list/"})
    public String redirect() {
        return "redirect:/supplier/list/1";
    }

    @RequestMapping("/supplier/list/{page}")
    public String list(Model model, HttpSession session,
                       @ModelAttribute("searchForm") Supplier searchForm,
                       @PathVariable("page") int page) {
        paging paging = new paging(8);
        paging.setCurrentPage(page);
        model.addAttribute("suppliers", supplierService.findAll(searchForm, paging));
        model.addAttribute("paging", paging);
        transferFlash(model, session);
        return "supplier-list";
    }

    @GetMapping("/supplier/add")
    public String add(Model model) {
        model.addAttribute("model", new Supplier());
        model.addAttribute("titleForm", "Thêm nhà cung cấp");
        model.addAttribute("Viewonly", false);
        return "supplier-action";
    }

    @GetMapping("/supplier/edit/{id}")
    public String edit(Model model, @PathVariable int id) {
        Supplier supplier = supplierService.findById(id);
        if (supplier == null) return "redirect:/supplier/list";
        model.addAttribute("model", supplier);
        model.addAttribute("titleForm", "Chỉnh sửa nhà cung cấp");
        model.addAttribute("Viewonly", false);
        return "supplier-action";
    }

    @GetMapping("/supplier/view/{id}")
    public String view(Model model, @PathVariable int id) {
        Supplier supplier = supplierService.findById(id);
        if (supplier == null) return "redirect:/supplier/list";
        model.addAttribute("model", supplier);
        model.addAttribute("titleForm", "Chi tiết nhà cung cấp");
        model.addAttribute("Viewonly", true);
        return "supplier-action";
    }

    @PostMapping("/supplier/save")
    public String save(Model springModel,
                       @Valid @ModelAttribute("model") Supplier supplier,
                       BindingResult bindingResult,
                       HttpSession session) {
        boolean isEdit = supplier.getId() != null && supplier.getId() != 0;
        if (bindingResult.hasErrors()) {
            springModel.addAttribute("titleForm", isEdit ? "Chỉnh sửa nhà cung cấp" : "Thêm nhà cung cấp");
            springModel.addAttribute("model", supplier);
            springModel.addAttribute("Viewonly", false);
            return "supplier-action";
        }
        try {
            if (isEdit) {
                supplierService.update(supplier);
                session.setAttribute(constant.MSG_SUCCESS, "Cập nhật nhà cung cấp thành công!");
            } else {
                supplierService.save(supplier);
                session.setAttribute(constant.MSG_SUCCESS, "Thêm nhà cung cấp mới thành công!");
            }
        } catch (Exception e) {
            log.error("Error saving supplier", e);
            session.setAttribute(constant.MSG_ERROR, "Lỗi lưu nhà cung cấp: " + e.getMessage());
        }
        return "redirect:/supplier/list";
    }

    @GetMapping("/supplier/delete/{id}")
    public String delete(HttpSession session, @PathVariable int id) {
        try {
            supplierService.delete(id);
            session.setAttribute(constant.MSG_SUCCESS, "Đã xóa nhà cung cấp.");
        } catch (Exception e) {
            log.error("Error deleting supplier", e);
            session.setAttribute(constant.MSG_ERROR, "Không thể xóa nhà cung cấp: " + e.getMessage());
        }
        return "redirect:/supplier/list";
    }

    @GetMapping("/api/supplier/check")
    @ResponseBody
    public ResponseEntity<?> checkSupplier(@RequestParam String code) {
        List<Supplier> results = supplierService.findByCode(code.trim());
        if (results != null && !results.isEmpty()) {
            Supplier s = results.get(0);
            Map<String, Object> dto = new LinkedHashMap<>();
            dto.put("id", s.getId());
            dto.put("code", s.getCode());
            dto.put("name", s.getName());
            dto.put("phone", s.getPhone() != null ? s.getPhone() : "");
            dto.put("email", s.getEmail() != null ? s.getEmail() : "");
            dto.put("address", s.getAddress() != null ? s.getAddress() : "");
            dto.put("taxCode", s.getTaxCode() != null ? s.getTaxCode() : "");
            dto.put("contactPerson", s.getContactPerson() != null ? s.getContactPerson() : "");
            dto.put("notes", s.getNotes() != null ? s.getNotes() : "");
            return ResponseEntity.ok(dto);
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("success", false, "message", "Mã nhà cung cấp chưa tồn tại, bạn có thể tạo mới."));
    }

    private void transferFlash(Model model, HttpSession session) {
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
