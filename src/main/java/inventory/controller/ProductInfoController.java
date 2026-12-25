package inventory.controller;

import inventory.dao.entity.Category;
import inventory.dao.entity.ProductInfo;
import inventory.service.AdminCatalogService;
import inventory.service.ProductService;
import inventory.utils.constant;
import inventory.validate.ProductInfoValidator;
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
public class ProductInfoController {
    private static final Logger log = LoggerFactory.getLogger(ProductInfoController.class);
    private final ProductService productService;
    private final ProductInfoValidator productInfoValidator;
    private final AdminCatalogService catalog;

    public ProductInfoController(ProductService productService, ProductInfoValidator productInfoValidator,
                                 AdminCatalogService catalog) {
        this.catalog = catalog;
        this.productService = productService;
        this.productInfoValidator = productInfoValidator;
    }

    @InitBinder
    protected void initBinder(WebDataBinder binder) {
        if (binder.getTarget() != null && binder.getTarget().getClass() == ProductInfo.class) {
            binder.addValidators(productInfoValidator);
        }
    }

    @RequestMapping(value = {"/product-info/list", "/product-info/list/"})
    public String redirect() {
        return "redirect:/product-info/list/1";
    }

    @RequestMapping(value = "/product-info/list/{page}")
    public String productInfoList(Model model, HttpSession session,
                                  @ModelAttribute("searchForm") ProductInfo searchForm,
                                  @RequestParam(required = false) Integer categoryId,
                                  @PathVariable("page") int page) {
        model.addAttribute("catalog", catalog.products(searchForm, categoryId, page));
        transferFlashMessages(model, session);
        return "ProductInfo-List";
    }

    @GetMapping("/product-info/add")
    public String productInfoAdd(Model model) {
        model.addAttribute("model", new ProductInfo());
        model.addAttribute("categoryList", buildCategoryMap());
        model.addAttribute("titleForm", "Thêm Sản phẩm");
        model.addAttribute("viewOnly", false);
        return "product-action";
    }

    @GetMapping("/product-info/edit/{id}")
    public String productInfoEdit(Model model, @PathVariable int id) {
        ProductInfo productInfo = productService.FindByIdProduct(id);
        if (productInfo == null) {
            return "redirect:/product-info/list";
        }
        model.addAttribute("categoryList", buildCategoryMap());
        model.addAttribute("titleForm", "Chỉnh sửa Sản phẩm");
        model.addAttribute("model", productInfo);
        model.addAttribute("viewOnly", false);
        return "product-action";
    }

    @GetMapping("/product-info/view/{id}")
    public String productInfoView(Model model, @PathVariable int id) {
        ProductInfo productInfo = productService.FindByIdProduct(id);
        if (productInfo == null) {
            return "redirect:/product-info/list";
        }
        model.addAttribute("categoryList", buildCategoryMap());
        model.addAttribute("titleForm", "Chi tiết Sản phẩm");
        model.addAttribute("model", productInfo);
        model.addAttribute("viewOnly", true);
        return "product-action"; // ĐÃ SỬA: trả về product-action thay vì ProductInfo-List
    }

    @PostMapping("/product-info/save")
    public String productInfoSave(Model springModel,
                                  @Valid @ModelAttribute("model") ProductInfo productInfo,
                                  BindingResult bindingResult,
                                  HttpSession session) {
        boolean isEdit = productInfo.getId() != null && productInfo.getId() != 0;
        if (bindingResult.hasErrors()) {
            springModel.addAttribute("titleForm", isEdit ? "Chỉnh sửa Sản phẩm" : "Thêm Sản phẩm");
            springModel.addAttribute("categoryList", buildCategoryMap());
            springModel.addAttribute("model", productInfo);
            springModel.addAttribute("viewOnly", false); // ĐÃ SỬA: đúng chữ viewOnly
            return "product-action";
        }

        try {
            if (isEdit) {
                productService.Update(productInfo);
                session.setAttribute(constant.MSG_SUCCESS, "Cập nhật sản phẩm thành công!");
            } else {
                productService.saveProductInfo(productInfo);
                session.setAttribute(constant.MSG_SUCCESS, "Thêm sản phẩm thành công!");
            }
        } catch (Exception e) {
            log.error("Error saving product", e);
            session.setAttribute(constant.MSG_ERROR, "Lỗi lưu sản phẩm: " + e.getMessage());
        }
        return "redirect:/product-info/list";
    }

    @GetMapping("/product-info/delete/{id}")
    public String productInfoDelete(HttpSession session, @PathVariable int id) {
        ProductInfo productInfo = productService.FindByIdProduct(id);
        if (productInfo == null) {
            return "redirect:/product-info/list";
        }
        try {
            productService.delete(productInfo);
            session.setAttribute(constant.MSG_SUCCESS, "Xóa sản phẩm thành công!");
        } catch (Exception e) {
            log.error("Error deleting product id={}", id, e);
            session.setAttribute(constant.MSG_ERROR, "Lỗi xóa sản phẩm: " + e.getMessage());
        }
        return "redirect:/product-info/list";
    }

    @GetMapping("/api/check-code")
    @ResponseBody
    public ResponseEntity<?> checkProductCode(@RequestParam String code) {
        List<ProductInfo> results = productService.FindByCodeProduct(code.trim());
        if (results != null && !results.isEmpty()) {
            ProductInfo p = results.get(0);
            Map<String, Object> dto = new LinkedHashMap<>();
            dto.put("id", p.getId());
            dto.put("code", p.getCode());
            dto.put("name", p.getName());
            dto.put("description", p.getDescription());
            dto.put("imgUrl", p.getImgUrl());
            dto.put("minStock", p.getEffectiveMinStock());
            if (p.getCate() != null) {
                dto.put("cateId", p.getCate().getId());
            }
            return ResponseEntity.ok(dto);
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("success", false, "message", "Mã sản phẩm chưa tồn tại"));
    }

    private Map<String, String> buildCategoryMap() {
        List<Category> categoryList = productService.FindAll(null, null);
        Map<String, String> map = new LinkedHashMap<>();
        for (Category category : categoryList) {
            map.put(String.valueOf(category.getId()), category.getName());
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
