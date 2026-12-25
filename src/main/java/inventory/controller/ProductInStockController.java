package inventory.controller;

import inventory.dao.entity.ProductInStock;
import inventory.service.AdminCatalogService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class ProductInStockController {
    private final AdminCatalogService catalog;

    public ProductInStockController(AdminCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping({"/product-in-stock/list", "/product-in-stock/list/"})
    public String redirect() {
        return "redirect:/product-in-stock/list/1";
    }

    @GetMapping("/product-in-stock/list/{page}")
    public String list(Model model, @ModelAttribute("searchForm") ProductInStock filter,
                       @RequestParam(required = false) Integer categoryId, @PathVariable("page") int page) {
        model.addAttribute("catalog", catalog.stock(filter, categoryId, page));
        return "product-in-stock";
    }
}
