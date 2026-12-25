package inventory.controller;

import inventory.dao.NewsletterRepository;
import inventory.dao.entity.Voucher;
import inventory.model.ApiResponse;
import java.util.Locale;
import inventory.model.paging;
import inventory.service.VoucherBannerGeneratorService;
import inventory.service.VoucherService;
import inventory.utils.constant;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Controller
public class VoucherController {
    private final VoucherService voucherService;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private NewsletterRepository newsletter;
    private final VoucherBannerGeneratorService bannerGenerator;

    @org.springframework.beans.factory.annotation.Autowired
    public VoucherController(VoucherService voucherService,
                             VoucherBannerGeneratorService bannerGenerator) {
        this.voucherService = voucherService;
        this.bannerGenerator = bannerGenerator;
    }

    public VoucherController(VoucherService voucherService) {
        this(voucherService, new VoucherBannerGeneratorService());
    }

    @PostMapping("/api/shop/newsletter")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, String>>> subscribe(@RequestBody(required = false) Map<String, String> body) {
        String email = body == null ? null : body.get("email");
        email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !email.matches("^[^\\s@]+@[^\\s@.]+(?:\\.[^\\s@.]+)+$")) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Vui lòng nhập địa chỉ email hợp lệ."));
        }
        if (newsletter == null) {
            return ResponseEntity.status(503).body(ApiResponse.error("Dịch vụ đăng ký nhận ưu đãi tạm thời chưa sẵn sàng."));
        }
        newsletter.subscribe(email);
        Map<String, String> offer = new LinkedHashMap<>();
        voucherService.findActivePublicVouchers().stream()
                .filter(v -> !voucherService.isSingleUseNewCustomerVoucher(v))
                .min(java.util.Comparator.comparing(v -> v.getMinOrderAmount() == null
                        ? BigDecimal.ZERO : v.getMinOrderAmount()))
                .ifPresent(v -> {
                    offer.put("code", v.getCode());
                    offer.put("conditions", v.getMinOrderShortLabel());
                });
        return ResponseEntity.ok(ApiResponse.ok("Đã ghi nhận đăng ký nhận ưu đãi.", offer));
    }

    @GetMapping({"/voucher/list", "/voucher/list/"})
    public String redirectList() {
        return "redirect:/voucher/list/1";
    }

    @GetMapping("/voucher/list/{page}")
    public String listVouchers(Model model,
                               HttpSession session,
                               @PathVariable int page,
                               @RequestParam(required = false, defaultValue = "") String keyword) {
        paging paging = new paging(10);
        paging.setCurrentPage(Math.max(1, page));
        java.util.List<Voucher> pageVouchers = voucherService.findAllAdmin(keyword, paging);
        java.util.List<Voucher> allVouchers = voucherService.findAllAdmin("", null);
        LocalDate today = LocalDate.now();
        model.addAttribute("today", today);
        long activeCount = 0;
        long totalUsedCount = 0;
        if (allVouchers != null) {
            for (Voucher v : allVouchers) {
                if (v.isCurrentlyValid(today)) activeCount++;
                if (v.getUsedCount() != null) totalUsedCount += v.getUsedCount();
            }
        }
        model.addAttribute("subscriberCount", newsletter != null ? newsletter.count() : 0L);
        model.addAttribute("vouchers", pageVouchers);
        model.addAttribute("totalVoucherCount", allVouchers != null ? allVouchers.size() : 0);
        model.addAttribute("activeVoucherCount", activeCount);
        model.addAttribute("totalVoucherUsed", totalUsedCount);
        model.addAttribute("paging", paging);
        model.addAttribute("keyword", keyword);
        transferFlash(model, session);
        return "voucher-list";
    }

    @GetMapping("/voucher/add")
    public String addVoucher(Model model) {
        Voucher v = new Voucher();
        v.setBannerTheme("TET_RED_GOLD");
        v.setStartDate(LocalDate.now());
        v.setEndDate(LocalDate.now().plusMonths(3));
        model.addAttribute("model", v);
        model.addAttribute("titleForm", "Thêm mã giảm giá (Voucher)");
        model.addAttribute("viewOnly", false);
        return "voucher-action";
    }

    @GetMapping("/voucher/edit/{id}")
    public String editVoucher(@PathVariable int id, Model model, HttpSession session) {
        Voucher v = voucherService.findById(id);
        if (v == null) {
            session.setAttribute(constant.MSG_ERROR, "Không tìm thấy mã giảm giá.");
            return "redirect:/voucher/list/1";
        }
        model.addAttribute("model", v);
        model.addAttribute("titleForm", "Chỉnh sửa mã giảm giá");
        model.addAttribute("viewOnly", false);
        return "voucher-action";
    }

    @GetMapping("/voucher/view/{id}")
    public String viewVoucher(@PathVariable int id, Model model, HttpSession session) {
        Voucher v = voucherService.findById(id);
        if (v == null) {
            session.setAttribute(constant.MSG_ERROR, "Không tìm thấy mã giảm giá.");
            return "redirect:/voucher/list/1";
        }
        model.addAttribute("model", v);
        model.addAttribute("titleForm", "Chi tiết mã giảm giá");
        model.addAttribute("viewOnly", true);
        return "voucher-action";
    }

    @PostMapping("/voucher/save")
    public String saveVoucher(@ModelAttribute("model") Voucher form, Model model, HttpSession session) {
        try {
            voucherService.saveOrUpdate(form);
            session.setAttribute(constant.MSG_SUCCESS, "Đã lưu mã giảm giá thành công!");
            return "redirect:/voucher/list/1";
        } catch (IllegalArgumentException ex) {
            model.addAttribute(constant.MSG_ERROR, ex.getMessage());
            model.addAttribute("model", form);
            model.addAttribute("titleForm", form.getId() != null ? "Chỉnh sửa mã giảm giá" : "Thêm mã giảm giá (Voucher)");
            model.addAttribute("viewOnly", false);
            return "voucher-action";
        }
    }

    @PostMapping("/voucher/toggle/{id}")
    public String toggleVoucher(@PathVariable int id, HttpSession session) {
        try {
            boolean active = voucherService.toggleActive(id);
            session.setAttribute(constant.MSG_SUCCESS, active ? "Đã kích hoạt mã giảm giá." : "Đã tạm tắt mã giảm giá.");
        } catch (IllegalArgumentException ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return "redirect:/voucher/list/1";
    }

    @PostMapping("/voucher/regenerate-banners")
    public String regenerateAllBanners(HttpSession session) {
        int updated = voucherService.regenerateAllBanners(false);
        session.setAttribute(constant.MSG_SUCCESS, "Đã tự động tạo mới ảnh banner cho " + updated + " mã Voucher!");
        return "redirect:/voucher/list/1";
    }

    @GetMapping(value = "/api/shop/voucher/banner/{id}.png", produces = MediaType.IMAGE_PNG_VALUE)
    @ResponseBody
    public ResponseEntity<byte[]> getVoucherBannerPng(@PathVariable int id,
                                                      @RequestParam(required = false, defaultValue = "false") boolean download) {
        Voucher v = voucherService.findById(id);
        if (v == null) {
            return ResponseEntity.notFound().build();
        }
        byte[] png = bannerGenerator.renderVoucherBannerPng(v);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_PNG);
        if (download) {
            String safeCode = v.getCode() != null ? v.getCode().replaceAll("[^A-Za-z0-9_-]", "") : String.valueOf(id);
            headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"banner-" + safeCode + ".png\"");
        }
        return ResponseEntity.ok()
                .headers(headers)
                .cacheControl(download ? CacheControl.noStore() : CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic())
                .body(png);
    }

    @GetMapping(value = "/api/shop/voucher/banner-preview.png", produces = MediaType.IMAGE_PNG_VALUE)
    @ResponseBody
    public ResponseEntity<byte[]> previewVoucherBannerPng(
            @RequestParam(required = false, defaultValue = "XUANVUI") String code,
            @RequestParam(required = false, defaultValue = "Đón Tết cùng Apple VN/A") String name,
            @RequestParam(required = false, defaultValue = "PERCENT") String discountType,
            @RequestParam(required = false, defaultValue = "10") String discountValue,
            @RequestParam(required = false, defaultValue = "2000000") String maxDiscount,
            @RequestParam(required = false, defaultValue = "5000000") String minOrderAmount,
            @RequestParam(required = false, defaultValue = "100") int usageLimit,
            @RequestParam(required = false, defaultValue = "") String endDate,
            @RequestParam(required = false, defaultValue = "TET_RED_GOLD") String bannerTheme) {
        Voucher draft = new Voucher();
        draft.setCode(code != null && !code.isBlank() ? code.trim().toUpperCase() : "APPLE10");
        draft.setName(name != null && !name.isBlank() ? name.trim() : "Chương trình ưu đãi chính hãng VN/A");
        draft.setDiscountType(Voucher.TYPE_FIXED.equalsIgnoreCase(discountType) ? Voucher.TYPE_FIXED : Voucher.TYPE_PERCENT);
        draft.setDiscountValue(parseDecimal(discountValue, new BigDecimal("10")));
        draft.setMaxDiscount(parseDecimal(maxDiscount, BigDecimal.ZERO));
        draft.setMinOrderAmount(parseDecimal(minOrderAmount, BigDecimal.ZERO));
        draft.setUsageLimit(Math.max(0, usageLimit));
        draft.setUsedCount(0);
        draft.setBannerTheme(bannerTheme);
        if (endDate != null && !endDate.isBlank()) {
            try {
                draft.setEndDate(LocalDate.parse(endDate.trim()));
            } catch (Exception ignored) {
            }
        }
        byte[] png = bannerGenerator.renderVoucherBannerPng(draft);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noStore())
                .body(png);
    }

    private BigDecimal parseDecimal(String raw, BigDecimal fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return new BigDecimal(raw.replaceAll("[^0-9.]", ""));
        } catch (Exception ex) {
            return fallback;
        }
    }

    @GetMapping("/api/voucher/check")
    @ResponseBody
    public ResponseEntity<?> checkVoucherCode(@RequestParam String code) {
        Voucher v = voucherService.findByCode(code);
        if (v != null) {
            Map<String, Object> dto = new LinkedHashMap<>();
            dto.put("id", v.getId());
            dto.put("code", v.getCode());
            dto.put("name", v.getName());
            dto.put("active", Integer.valueOf(1).equals(v.getActiveFlag()));
            return ResponseEntity.ok(dto);
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("success", false, "message", "Mã giảm giá chưa tồn tại, bạn có thể tạo mới."));
    }

    private void transferFlash(Model model, HttpSession session) {
        if (session == null) return;
        Object s = session.getAttribute(constant.MSG_SUCCESS);
        if (s != null) {
            model.addAttribute(constant.MSG_SUCCESS, s);
            session.removeAttribute(constant.MSG_SUCCESS);
        }
        Object e = session.getAttribute(constant.MSG_ERROR);
        if (e != null) {
            model.addAttribute(constant.MSG_ERROR, e);
            session.removeAttribute(constant.MSG_ERROR);
        }
    }
}
