package inventory.controller;

import inventory.dao.entity.Invoice;
import inventory.dao.entity.ProductInfo;
import inventory.model.paging;
import inventory.service.GoodsReceiptReport;
import inventory.service.InvoiceService;
import inventory.service.ProductService;
import inventory.service.SupplierService;
import inventory.utils.constant;
import inventory.validate.InvoiceValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.servlet.http.HttpServletResponse;
import javax.validation.Valid;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
public class WarehouseInvoiceController {
    private static final Logger log = LoggerFactory.getLogger(WarehouseInvoiceController.class);
    private static final String ROOT = "/{kind:goods-receipt|goods-issue}";
    private static final String LIST = "redirect:/{kind}/list/1";

    private final InvoiceService invoices;
    private final ProductService products;
    private final SupplierService suppliers;
    private final InvoiceValidator validator;
    private final GoodsReceiptReport report;

    public WarehouseInvoiceController(InvoiceService invoices, ProductService products,
                                      SupplierService suppliers, InvoiceValidator validator,
                                      GoodsReceiptReport report) {
        this.invoices = invoices;
        this.products = products;
        this.suppliers = suppliers;
        this.validator = validator;
        this.report = report;
    }

    @InitBinder("model")
    void bindInvoice(WebDataBinder binder) {
        binder.setAllowedFields("id", "code", "qty", "price", "product.id", "supplier.id");
        binder.addValidators(validator);
    }

    @InitBinder("searchForm")
    void bindSearch(WebDataBinder binder) {
        binder.setAllowedFields("code", "fromdate", "todate");
    }

    @GetMapping({ROOT + "/list", ROOT + "/list/"})
    public String redirect() {
        return LIST;
    }

    @GetMapping(ROOT + "/list/{page}")
    public String list(@PathVariable String kind, @PathVariable int page,
                       @ModelAttribute("searchForm") Invoice filter, Model model) {
        paging pagination = new paging(4);
        pagination.setCurrentPage(page);
        filter.setType(type(kind));
        model.addAttribute("invoices", invoices.findInvoices(filter, pagination));
        model.addAttribute("paging", pagination);
        return template(kind) + "-list";
    }

    @GetMapping(ROOT + "/add")
    public String add(@PathVariable String kind, Model model, @RequestParam(required = false) Integer productId,
                      @RequestParam(required = false) Integer qty, @RequestParam(required = false) BigDecimal price) {
        Invoice invoice = new Invoice();
        if (productId != null) {
            ProductInfo product = new ProductInfo();
            product.setId(productId);
            invoice.setProduct(product);
        }
        if (qty != null && qty > 0) invoice.setQty(qty);
        if (price != null && price.signum() > 0) invoice.setPrice(price);
        return form(kind, model, invoice, false);
    }

    @GetMapping(ROOT + "/{mode:edit|view}/{id}")
    public String open(@PathVariable String kind, @PathVariable String mode, @PathVariable int id,
                       Model model, RedirectAttributes flash) {
        Invoice invoice = invoices.FindByIdProduct(id);
        if (!matches(invoice, kind)) return missing(flash);
        return form(kind, model, invoice, "view".equals(mode));
    }

    private String form(String kind, Model model, Invoice invoice, boolean readOnly) {
        String action = readOnly ? "Chi tiết " : isEdit(invoice) ? "Chỉnh sửa " : "Tạo ";
        model.addAttribute("titleForm", action + label(kind));
        model.addAttribute("Viewonly", readOnly);
        model.addAttribute("products", products.listActiveProducts());
        if (isReceipt(kind)) model.addAttribute("mapSupplier", suppliers.buildSupplierMap());
        model.addAttribute("model", invoice);
        return template(kind) + "-action";
    }

    @PostMapping(ROOT + "/save")
    public String save(@PathVariable String kind, @Valid @ModelAttribute("model") Invoice invoice,
                       BindingResult errors, Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) return form(kind, model, invoice, false);
        boolean edit = isEdit(invoice);
        if (edit && !matches(invoices.FindByIdProduct(invoice.getId()), kind)) return missing(flash);
        invoice.setType(type(kind));
        if (!isReceipt(kind)) invoice.setSupplier(null);
        try {
            if (edit) invoices.Update(invoice);
            else invoices.saveInvoice(invoice);
            flash.addFlashAttribute(constant.MSG_SUCCESS, (edit ? "Đã cập nhật " : "Đã tạo ") + label(kind) + ".");
            return LIST;
        } catch (IllegalArgumentException | IllegalStateException ex) {
            model.addAttribute(constant.MSG_ERROR, ex.getMessage());
        } catch (Exception ex) {
            log.error("Cannot save {} invoice {}", kind, invoice.getCode(), ex);
            model.addAttribute(constant.MSG_ERROR, "Không thể lưu phiếu. Vui lòng kiểm tra lại thông tin.");
        }
        return form(kind, model, invoice, false);
    }

    @PostMapping(ROOT + "/delete/{id}")
    public String delete(@PathVariable String kind, @PathVariable int id, RedirectAttributes flash) {
        Invoice invoice = invoices.FindByIdProduct(id);
        if (!matches(invoice, kind)) return missing(flash);
        try {
            invoices.delete(invoice);
            flash.addFlashAttribute(constant.MSG_SUCCESS, "Đã xóa " + label(kind) + ".");
        } catch (Exception ex) {
            log.error("Cannot delete {} invoice {}", kind, id, ex);
            flash.addFlashAttribute(constant.MSG_ERROR, "Không thể xóa " + label(kind) + ". Vui lòng kiểm tra tồn kho.");
        }
        return LIST;
    }

    @GetMapping("/api" + ROOT + "/check")
    @ResponseBody
    public ResponseEntity<?> check(@PathVariable String kind, @RequestParam String code) {
        List<Invoice> results = invoices.FindByProperties(code.trim());
        if (results.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("success", false, "message", "Mã phiếu chưa tồn tại"));
        }
        Invoice invoice = results.get(0);
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("code", invoice.getCode());
        if (matches(invoice, kind)) {
            dto.put("id", invoice.getId());
            dto.put("qty", invoice.getQty());
            dto.put("price", invoice.getPrice());
            if (invoice.getProduct() != null) dto.put("productId", invoice.getProduct().getId());
            if (invoice.getSupplier() != null) dto.put("supplierId", invoice.getSupplier().getId());
        }
        return ResponseEntity.ok(dto);
    }

    @GetMapping(ROOT + "/export")
    public void export(@PathVariable String kind, @ModelAttribute("searchForm") Invoice filter,
                       HttpServletResponse response) throws IOException {
        filter.setType(type(kind));
        report.exportInvoicesToExcel(invoices.findInvoices(filter, null), response, !isReceipt(kind));
    }

    private static boolean isEdit(Invoice invoice) {
        return invoice.getId() != null && invoice.getId() > 0;
    }

    private static boolean matches(Invoice invoice, String kind) {
        return invoice != null && Integer.valueOf(type(kind)).equals(invoice.getType());
    }

    private static String missing(RedirectAttributes flash) {
        flash.addFlashAttribute(constant.MSG_ERROR, "Không tìm thấy phiếu thuộc loại đã chọn.");
        return LIST;
    }

    private static boolean isReceipt(String kind) { return "goods-receipt".equals(kind); }
    private static String template(String kind) { return isReceipt(kind) ? "GoodsReceipt" : "GoodsIssue"; }
    private static String label(String kind) { return isReceipt(kind) ? "phiếu nhập kho" : "phiếu xuất kho"; }
    private static int type(String kind) {
        return isReceipt(kind) ? constant.MSG_GOODS_RECIEPT : constant.MSG_GOODS_ISSUES;
    }
}
