package inventory.controller;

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
        List<ShopProductView> allCatalog = catalogService.browseProducts("", null, "default", "", false);

        model.addAttribute("item", view);
        model.addAttribute("reviews", reviews);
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
        candidates.sort((a, b) -> {
            java.math.BigDecimal pa = a.getSellPrice() != null ? a.getSellPrice() : java.math.BigDecimal.ZERO;
            java.math.BigDecimal pb = b.getSellPrice() != null ? b.getSellPrice() : java.math.BigDecimal.ZERO;
            return pb.compareTo(pa);
        });

        java.util.Set<String> seenCategories = new java.util.HashSet<>();
        java.util.Set<Integer> seenIds = new java.util.HashSet<>();
        for (ShopProductView item : candidates) {
            String cat = item.getCategoryName() != null ? item.getCategoryName().trim().toLowerCase() : "";
            if (!seenCategories.contains(cat)) {
                result.add(item);
                seenCategories.add(cat);
                seenIds.add(item.getProduct().getId());
                if (result.size() >= 4) return result;
            }
        }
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
