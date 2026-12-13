package inventory.controller;

import inventory.dao.StockNotifyRequestDAO;
import inventory.dao.entity.StockNotifyRequest;
import inventory.dao.entity.User;
import inventory.model.ApiResponse;
import inventory.model.ShopCartItem;
import inventory.model.ShopProductView;
import inventory.service.FlashSaleService;
import inventory.service.ReviewService;
import inventory.service.ShopCatalogService;
import inventory.service.VoucherService;
import inventory.utils.constant;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
public class ShopController {
    private final ShopCatalogService catalogService;
    private final VoucherService voucherService;
    private final ReviewService reviewService;
    private final FlashSaleService flashSaleService;
    private StockNotifyRequestDAO stockNotifyRequestDAO;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setStockNotifyRequestDAO(StockNotifyRequestDAO stockNotifyRequestDAO) {
        this.stockNotifyRequestDAO = stockNotifyRequestDAO;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public ShopController(ShopCatalogService catalogService,
                          VoucherService voucherService,
                          ReviewService reviewService,
                          FlashSaleService flashSaleService) {
        this.catalogService = catalogService;
        this.voucherService = voucherService;
        this.reviewService = reviewService;
        this.flashSaleService = flashSaleService;
    }

    public ShopController(ShopCatalogService catalogService,
                          VoucherService voucherService,
                          ReviewService reviewService) {
        this(catalogService, voucherService, reviewService, null);
    }

    @GetMapping({"/shop", "/shop/"})
    public String shopHome(Model model,
                           HttpSession session,
                           @RequestParam(required = false, defaultValue = "") String keyword,
                           @RequestParam(required = false) Integer categoryId,
                           @RequestParam(required = false, defaultValue = "default") String sort,
                           @RequestParam(required = false, defaultValue = "") String priceRange,
                           @RequestParam(required = false, defaultValue = "false") boolean inStockOnly) {
        if (flashSaleService != null) {
            flashSaleService.releaseExpiredHoldsIfNeeded();
        }
        List<ShopProductView> products = catalogService.browseProducts(keyword, categoryId, sort, priceRange, inStockOnly);
        List<ShopProductView> catalogForHero = (keyword.isEmpty() && categoryId == null && priceRange.isEmpty() && !inStockOnly)
                ? products
                : catalogService.browseProducts("", null, "default", "", false);
        List<ShopProductView> featuredProducts = pickHeroSpotlightProducts(catalogForHero);
        List<ShopProductView> flashDeals = (flashSaleService != null)
                ? flashSaleService.extractFlashSalesFrom(catalogForHero)
                : pickFlashDealProducts(catalogForHero);
        long inStockSkuCount = catalogForHero.stream().filter(ShopProductView::isInStock).count();
        List<inventory.dao.entity.Category> categories = catalogService.findAllCategories();
        List<Map<String, Object>> categoryCards = buildCategoryShowcaseCards(categories, catalogForHero);
        List<ShopProductView> tradeInTargets = new ArrayList<>();
        for (ShopProductView v : catalogForHero) {
            if (v != null && v.isInStock() && v.getSellPrice() != null
                    && v.getSellPrice().compareTo(new java.math.BigDecimal("5000000")) >= 0) {
                tradeInTargets.add(v);
            }
        }
        tradeInTargets.sort((a, b) -> b.getSellPrice().compareTo(a.getSellPrice()));

        model.addAttribute("products", products);
        model.addAttribute("featuredProducts", featuredProducts);
        model.addAttribute("flashDeals", flashDeals);
        model.addAttribute("flashSaleEndEpochMs",
                flashSaleService != null ? flashSaleService.resolveActiveFlashEndEpochMs(flashDeals) : 0L);
        model.addAttribute("categoryCards", categoryCards);
        model.addAttribute("tradeInTargets", tradeInTargets);
        model.addAttribute("totalCatalogSkuCount", catalogForHero.size());
        model.addAttribute("inStockSkuCount", inStockSkuCount);
        model.addAttribute("categories", categories);
        model.addAttribute("vouchers", voucherService.findActivePublicVouchers());
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("sort", sort);
        model.addAttribute("priceRange", priceRange);
        model.addAttribute("inStockOnly", inStockOnly);
        model.addAttribute("activeNav", "shop");
        model.addAttribute("cartCount", getCartTotalQty(session));
        transferFlash(model, session);
        return "shop/shop-home";
    }

    @GetMapping("/api/shop/search")
    @ResponseBody
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> apiQuickSearch(
            @RequestParam(required = false, defaultValue = "") String q) {
        List<ShopProductView> matches = catalogService.quickSearch(q, 6);
        List<Map<String, Object>> payload = new ArrayList<>();
        for (ShopProductView v : matches) {
            payload.add(toProductJson(v, false));
        }
        return ResponseEntity.ok(ApiResponse.ok(payload));
    }

    @GetMapping("/api/shop/product/{id}")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> apiProductQuickView(@PathVariable int id) {
        ShopProductView view = catalogService.getProductView(id);
        if (view == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Sản phẩm không tồn tại hoặc đã ngừng kinh doanh."));
        }
        return ResponseEntity.ok(ApiResponse.ok(toProductJson(view, true)));
    }

    @GetMapping("/api/shop/products/batch")
    @ResponseBody
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> apiProductsBatch(
            @RequestParam(required = false, defaultValue = "") String ids) {
        List<Map<String, Object>> payload = new ArrayList<>();
        if (ids == null || ids.trim().isEmpty()) {
            return ResponseEntity.ok(ApiResponse.ok(payload));
        }
        String[] parts = ids.split("[,;\\s]+");
        java.util.Set<Integer> seen = new java.util.LinkedHashSet<>();
        for (String p : parts) {
            if (seen.size() >= 30) break;
            try {
                int pid = Integer.parseInt(p.trim());
                if (pid > 0) seen.add(pid);
            } catch (NumberFormatException ignored) {
            }
        }
        for (Integer pid : seen) {
            ShopProductView view = catalogService.getProductView(pid);
            if (view != null) {
                payload.add(toProductJson(view, false));
            }
        }
        return ResponseEntity.ok(ApiResponse.ok(payload));
    }

    private Map<String, Object> toProductJson(ShopProductView v, boolean includeDescription) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", v.getProduct().getId());
        m.put("code", v.getProduct().getCode());
        m.put("name", v.getProduct().getName());
        m.put("categoryName", v.getCategoryName());
        m.put("imgUrl", v.getProduct().getImgUrl() != null ? v.getProduct().getImgUrl() : "");
        m.put("secondaryImgUrl", v.getSecondaryImgUrl());
        m.put("images", v.getAllImages());
        m.put("sellPrice", v.getSellPrice());
        m.put("installmentEligible", v.isInstallmentEligible());
        m.put("likeNew", v.isLikeNewProduct());
        m.put("conditionLabel", v.getConditionBadgeLabel());
        m.put("flashSaleEnabled", v.isFlashSaleEnabled());
        m.put("hasFlashDiscount", v.isHasFlashDiscount());
        m.put("flashSaleDisplayPrice", v.getFlashSaleDisplayPrice());
        m.put("flashDiscountPercent", v.getFlashDiscountPercent());
        m.put("flashSaleRemaining", v.getFlashSaleRemaining());
        m.put("flashSaleQty", v.getFlashSaleQty());
        m.put("flashSaleSoldOut", v.isFlashSaleSoldOut());
        m.put("availableQty", v.getAvailableQty());
        m.put("inStock", v.isInStock());
        m.put("isLowStock", v.isLowStock());
        m.put("showCardStockBadge", v.isShowCardStockBadge());
        m.put("stockStatusCode", v.getStockStatusCode());
        m.put("stockStatusLabel", v.getStockStatusLabel());
        m.put("warrantyMonths", v.getWarrantyMonths());
        m.put("avgRating", v.getAvgRating());
        m.put("reviewCount", v.getReviewCount());
        if (includeDescription) {
            m.put("storageOptions", v.getStorageOptions());
            m.put("colorOptions", v.getColorOptions());
            m.put("description", v.getShortSummary());
        }
        return m;
    }

    @GetMapping("/shop/product/{id}")
    public String productDetail(Model model, HttpSession session, @PathVariable int id) {
        ShopProductView view = catalogService.getProductView(id);
        if (view == null) {
            session.setAttribute(constant.MSG_ERROR, "Sản phẩm không tồn tại hoặc đã ngừng kinh doanh.");
            return "redirect:/shop";
        }

        List<inventory.dao.entity.ProductReview> reviews = reviewService.findByProductId(id);
        java.util.Set<Integer> verifiedReviewIds = reviewService.resolveVerifiedReviewIds(id, reviews);
        long commentReviewCount = 0;
        if (reviews != null) {
            for (inventory.dao.entity.ProductReview r : reviews) {
                if (r != null && r.getComment() != null && r.getComment().trim().length() >= 12) {
                    commentReviewCount++;
                }
            }
        }
        List<ShopProductView> allCatalog = catalogService.browseProducts("", null, "default", "", false);

        model.addAttribute("item", view);
        model.addAttribute("reviews", reviews);
        model.addAttribute("verifiedReviewIds", verifiedReviewIds);
        model.addAttribute("verifiedReviewCount", verifiedReviewIds.size());
        model.addAttribute("commentReviewCount", commentReviewCount);
        model.addAttribute("ratingSummary", reviewService.summarizeReviews(reviews));
        model.addAttribute("relatedProducts", catalogService.findRelatedFromCatalog(allCatalog, id, view.getCategoryId(), 4));
        model.addAttribute("bundleAccessories", pickBundleAccessoriesFrom(allCatalog, id));
        model.addAttribute("vouchers", voucherService.findActivePublicVouchers());
        model.addAttribute("activeNav", "shop");
        model.addAttribute("cartCount", getCartTotalQty(session));
        transferFlash(model, session);
        return "shop/shop-product-detail";
    }

    @PostMapping("/shop/product/{id}/review")
    public String submitReview(@PathVariable int id,
                               @RequestParam int rating,
                               @RequestParam String comment,
                               HttpSession session) {
        User currentUser = (session != null) ? (User) session.getAttribute(constant.userInf) : null;
        if (currentUser == null) {
            String target = "/shop/product/" + id;
            return "redirect:/login?redirect=" + URLEncoder.encode(target, StandardCharsets.UTF_8);
        }

        try {
            reviewService.submitReview(id, currentUser.getId(), rating, comment);
            catalogService.evictCache();
            session.setAttribute(constant.MSG_SUCCESS, "Cảm ơn bạn đã gửi đánh giá sản phẩm!");
        } catch (IllegalArgumentException ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return "redirect:/shop/product/" + id + "#reviews";
    }

    @PostMapping("/api/shop/reviews/{reviewId}/helpful")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> apiReviewHelpful(
            @PathVariable int reviewId,
            @RequestParam(required = false, defaultValue = "true") boolean add) {
        try {
            int count = reviewService.voteHelpful(reviewId, add);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("reviewId", reviewId);
            data.put("helpfulCount", count);
            return ResponseEntity.ok(ApiResponse.ok("Cảm ơn phản hồi của bạn!", data));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
        }
    }

    @PostMapping("/api/shop/stock-notify")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> apiRegisterStockNotify(
            @RequestParam int productId,
            @RequestParam(required = false, defaultValue = "") String customerName,
            @RequestParam String phone,
            @RequestParam(required = false, defaultValue = "") String email,
            HttpSession session) {
        ShopProductView view = catalogService.getProductView(productId);
        if (view == null || view.getProduct() == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Sản phẩm không tồn tại hoặc đã ngừng kinh doanh."));
        }
        String cleanPhone = phone != null ? phone.trim() : "";
        if (!cleanPhone.matches("^[0-9+\\-\\s().]{8,20}$")) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Vui lòng nhập số điện thoại hợp lệ (8-20 số)."));
        }
        String cleanEmail = email != null ? email.trim() : "";
        if (!cleanEmail.isEmpty() && !cleanEmail.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Địa chỉ email không đúng định dạng."));
        }

        User currentUser = (session != null) ? (User) session.getAttribute(constant.userInf) : null;
        String finalName = (customerName != null && !customerName.trim().isEmpty())
                ? customerName.trim()
                : (currentUser != null && currentUser.getName() != null ? currentUser.getName() : "Khách hàng");

        boolean alreadyRegistered = false;
        if (stockNotifyRequestDAO != null) {
            List<StockNotifyRequest> existing = stockNotifyRequestDAO.findWaitingByProductAndPhone(productId, cleanPhone);
            if (existing != null && !existing.isEmpty()) {
                alreadyRegistered = true;
            } else {
                StockNotifyRequest req = new StockNotifyRequest();
                req.setProductId(productId);
                req.setProductCode(view.getProduct().getCode());
                req.setProductName(view.getProduct().getName());
                req.setUserId(currentUser != null ? currentUser.getId() : null);
                req.setCustomerName(finalName);
                req.setPhone(cleanPhone);
                req.setEmail(cleanEmail.isEmpty() ? (currentUser != null ? currentUser.getEmail() : "") : cleanEmail);
                req.setStatus("WAITING");
                req.setCreateDate(java.time.Instant.now());
                stockNotifyRequestDAO.save(req);
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("productId", productId);
        data.put("productName", view.getProduct().getName());
        data.put("phone", cleanPhone);
        data.put("alreadyRegistered", alreadyRegistered);
        String msg = alreadyRegistered
                ? "Số " + cleanPhone + " đã đăng ký nhận tin cho \"" + view.getProduct().getName() + "\". Chúng tôi sẽ ưu tiên báo ngay khi hàng về!"
                : "Đã đăng ký thành công! Chúng tôi sẽ thông báo qua " + cleanPhone + " ngay khi \"" + view.getProduct().getName() + "\" có hàng lại.";
        return ResponseEntity.ok(ApiResponse.ok(msg, data));
    }

    private List<ShopProductView> pickFlashDealProducts(List<ShopProductView> source) {
        List<ShopProductView> candidates = new ArrayList<>();
        if (source == null) return candidates;
        for (ShopProductView item : source) {
            if (item != null && item.isInStock()
                    && item.getProduct() != null
                    && item.getProduct().getImgUrl() != null
                    && !item.getProduct().getImgUrl().trim().isEmpty()) {
                candidates.add(item);
            }
        }
        candidates.sort((a, b) -> {
            int lowCmp = Boolean.compare(b.isLowStock(), a.isLowStock());
            if (lowCmp != 0) return lowCmp;
            int qtyCmp = Integer.compare(a.getAvailableQty(), b.getAvailableQty());
            if (qtyCmp != 0) return qtyCmp;
            return b.getSellPrice().compareTo(a.getSellPrice());
        });
        return candidates.size() > 4 ? new ArrayList<>(candidates.subList(0, 4)) : candidates;
    }

    private List<ShopProductView> pickBundleAccessoriesFrom(List<ShopProductView> all, int excludeProductId) {
        List<ShopProductView> preferred = new ArrayList<>();
        List<ShopProductView> fallback = new ArrayList<>();
        if (all != null) {
            List<ShopProductView> sorted = new ArrayList<>(all);
            sorted.sort(java.util.Comparator.comparing(v -> v.getSellPrice() != null ? v.getSellPrice() : java.math.BigDecimal.ZERO));
            for (ShopProductView v : sorted) {
                if (v == null || v.getProduct() == null || v.getProduct().getId() == null) continue;
                if (v.getProduct().getId().equals(excludeProductId) || !v.isInStock()) continue;
                String cat = v.getCategoryName() != null ? v.getCategoryName().toLowerCase() : "";
                String name = v.getProduct().getName() != null ? v.getProduct().getName().toLowerCase() : "";
                if (cat.contains("phụ kiện") || name.contains("sạc") || name.contains("ốp")
                        || name.contains("airpods") || name.contains("combo") || name.contains("watch")) {
                    preferred.add(v);
                } else {
                    fallback.add(v);
                }
            }
        }
        List<ShopProductView> out = new ArrayList<>();
        for (ShopProductView v : preferred) {
            out.add(v);
            if (out.size() >= 3) return out;
        }
        if (out.isEmpty()) {
            for (ShopProductView v : fallback) {
                out.add(v);
                if (out.size() >= 3) break;
            }
        }
        return out;
    }

    private List<Map<String, Object>> buildCategoryShowcaseCards(
            List<inventory.dao.entity.Category> categories,
            List<ShopProductView> catalog) {
        List<Map<String, Object>> cards = new ArrayList<>();
        if (categories == null) return cards;
        for (inventory.dao.entity.Category c : categories) {
            if (c == null || c.getId() == null) continue;
            int count = 0;
            int inStockCount = 0;
            java.math.BigDecimal minPrice = null;
            String coverImg = "";
            for (ShopProductView item : catalog) {
                if (item == null || item.getProduct() == null) continue;
                Integer catId = item.getCategoryId() != null
                        ? item.getCategoryId()
                        : (item.getProduct().getCate() != null ? item.getProduct().getCate().getId() : null);
                if (c.getId().equals(catId)) {
                    count++;
                    if (item.isInStock()) inStockCount++;
                    if (item.getSellPrice() != null && (minPrice == null || item.getSellPrice().compareTo(minPrice) < 0)) {
                        minPrice = item.getSellPrice();
                    }
                    if (coverImg.isEmpty() && item.getProduct().getImgUrl() != null && !item.getProduct().getImgUrl().trim().isEmpty()) {
                        coverImg = item.getProduct().getImgUrl();
                    }
                }
            }
            if (count == 0) continue;
            Map<String, Object> card = new LinkedHashMap<>();
            card.put("id", c.getId());
            card.put("name", c.getName());
            card.put("count", count);
            card.put("inStockCount", inStockCount);
            card.put("minPrice", minPrice != null ? minPrice : java.math.BigDecimal.ZERO);
            card.put("imgUrl", coverImg);
            cards.add(card);
        }
        return cards;
    }

    private List<ShopProductView> pickHeroSpotlightProducts(List<ShopProductView> source) {
        List<ShopProductView> result = new ArrayList<>();
        if (source == null || source.isEmpty()) return result;

        List<ShopProductView> candidates = new ArrayList<>();
        for (ShopProductView item : source) {
            if (item != null && item.isInStock()
                    && item.getProduct() != null
                    && item.getProduct().getImgUrl() != null
                    && !item.getProduct().getImgUrl().trim().isEmpty()) {
                candidates.add(item);
            }
        }

        java.util.Set<Integer> seenIds = new java.util.HashSet<>();
        // Executive Dark Titanium Hero priority lineup:
        // 1. MacBook Pro M4 14 inch, 2. iPhone Duo Fold Star White, 3. iPad Pro M4 13 inch, 4. iPhone 17 Pro Max
        String[][] priorityPatterns = {
                {"MBP-M4-14", "macbook pro m4"},
                {"IPDUO-512-SW", "iphone duo"},
                {"IPAD-PRO-M4-13", "ipad pro m4 13"},
                {"IP17PM-256-TS", "iphone 17 pro max"}
        };
        for (String[] pat : priorityPatterns) {
            for (ShopProductView item : candidates) {
                if (seenIds.contains(item.getProduct().getId())) continue;
                String code = item.getProduct().getCode() != null ? item.getProduct().getCode().trim().toUpperCase(java.util.Locale.ROOT) : "";
                String name = item.getProduct().getName() != null ? item.getProduct().getName().toLowerCase(java.util.Locale.ROOT) : "";
                if (code.equals(pat[0]) || name.contains(pat[1])) {
                    result.add(item);
                    seenIds.add(item.getProduct().getId());
                    break;
                }
            }
            if (result.size() >= 4) return result;
        }

        candidates.sort((a, b) -> {
            java.math.BigDecimal pa = a.getSellPrice() != null ? a.getSellPrice() : java.math.BigDecimal.ZERO;
            java.math.BigDecimal pb = b.getSellPrice() != null ? b.getSellPrice() : java.math.BigDecimal.ZERO;
            return pb.compareTo(pa);
        });

        for (ShopProductView item : candidates) {
            if (!seenIds.contains(item.getProduct().getId())) {
                result.add(item);
                seenIds.add(item.getProduct().getId());
                if (result.size() >= 4) break;
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private int getCartTotalQty(HttpSession session) {
        if (session == null) return 0;
        Object raw = session.getAttribute(constant.CART_SESSION);
        if (!(raw instanceof Map)) return 0;
        Map<Integer, ShopCartItem> cart = (Map<Integer, ShopCartItem>) raw;
        int sum = 0;
        for (ShopCartItem item : cart.values()) {
            sum += Math.max(0, item.getQty());
        }
        return sum;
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
