package inventory.controller;

import inventory.dao.entity.ProductInfo;
import inventory.dao.entity.StockCheck;
import inventory.dao.entity.User;
import inventory.model.paging;
import inventory.service.ProductService;
import inventory.service.StockCheckService;
import inventory.utils.constant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
public class StockCheckController {
    private static final Logger log = LoggerFactory.getLogger(StockCheckController.class);
    private final StockCheckService stockCheckService;
    private final ProductService productService;

    public StockCheckController(StockCheckService stockCheckService, ProductService productService) {
        this.stockCheckService = stockCheckService;
        this.productService = productService;
    }

    @RequestMapping({"/stock-check/list", "/stock-check/list/"})
    public String redirect() {
        return "redirect:/stock-check/list/1";
    }

    @RequestMapping("/stock-check/list/{page}")
    public String list(Model model, HttpSession session,
                       @ModelAttribute("searchForm") StockCheck searchForm,
                       @PathVariable("page") int page) {
        paging paging = new paging(8);
        paging.setCurrentPage(page);
        model.addAttribute("checks", stockCheckService.findAll(searchForm, paging));
        model.addAttribute("paging", paging);
        transferFlash(model, session);
        return "stock-check-list";
    }

    @GetMapping("/stock-check/add")
    public String add(Model model, @RequestParam(required = false) Integer productId) {
        StockCheck form = new StockCheck();
        String datePart = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        form.setCode("KK-" + datePart + "-" + (System.currentTimeMillis() % 1000));
        if (productId != null) {
            ProductInfo p = new ProductInfo();
            p.setId(productId);
            form.setProduct(p);
            form.setSystemQty(stockCheckService.getCurrentStockQty(productId));
            form.setActualQty(form.getSystemQty());
        } else {
            form.setSystemQty(0);
            form.setActualQty(0);
        }
        model.addAttribute("model", form);
        model.addAttribute("mapProduct", buildProductMap());
        model.addAttribute("titleForm", "Tạo phiếu kiểm kê & điều chỉnh tồn");
        model.addAttribute("Viewonly", false);
        return "stock-check-action";
    }

    @GetMapping("/stock-check/view/{id}")
    public String view(Model model, @PathVariable int id) {
        StockCheck sc = stockCheckService.findById(id);
        if (sc == null) return "redirect:/stock-check/list";
        model.addAttribute("model", sc);
        model.addAttribute("mapProduct", buildProductMap());
        model.addAttribute("titleForm", "Chi tiết phiếu kiểm kê");
        model.addAttribute("Viewonly", true);
        return "stock-check-action";
    }

    @PostMapping("/stock-check/save")
    public String save(@ModelAttribute("model") StockCheck form, Model springModel, HttpSession session) {
        User currentUser = (User) session.getAttribute(constant.userInf);
        try {
            stockCheckService.saveStockCheck(form, currentUser);
            session.setAttribute(constant.MSG_SUCCESS, "Đã lưu phiếu kiểm kê và cập nhật tồn kho thực tế!");
            return "redirect:/stock-check/list";
        } catch (Exception e) {
            log.warn("Stock check save failed: {}", e.getMessage());
            springModel.addAttribute(constant.MSG_ERROR, e.getMessage());
            springModel.addAttribute("model", form);
            springModel.addAttribute("mapProduct", buildProductMap());
            springModel.addAttribute("titleForm", "Tạo phiếu kiểm kê & điều chỉnh tồn");
            springModel.addAttribute("Viewonly", false);
            return "stock-check-action";
        }
    }

    @GetMapping("/api/stock-check/product-qty")
    @ResponseBody
    public ResponseEntity<?> getProductQty(@RequestParam int productId) {
        int qty = stockCheckService.getCurrentStockQty(productId);
        return ResponseEntity.ok(Map.of("success", true, "productId", productId, "systemQty", qty));
    }

    private Map<String, String> buildProductMap() {
        List<ProductInfo> products = productService.FindAllProduct(null, null);
        Map<String, String> map = new LinkedHashMap<>();
        for (ProductInfo p : products) {
            map.put(String.valueOf(p.getId()), p.getName() + " (" + p.getCode() + ")");
        }
        return map;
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
