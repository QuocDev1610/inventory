package inventory.controller;

import inventory.dao.entity.User;
import inventory.dao.entity.UserCartItem;
import inventory.model.ApiResponse;
import inventory.model.ShopCartItem;
import inventory.model.ShopProductView;
import inventory.service.FlashSaleService;
import inventory.service.ShopCatalogService;
import inventory.service.UserCartService;
import inventory.service.VoucherService;
import inventory.utils.constant;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.*;

@Controller
public class CartController {
    private static final String CART_DB_HYDRATED_ATTR = "SHOP_CART_DB_HYDRATED";

    private final ShopCatalogService catalogService;
    private final VoucherService voucherService;
    private final FlashSaleService flashSaleService;
    private final UserCartService userCartService;

    @org.springframework.beans.factory.annotation.Autowired
    public CartController(ShopCatalogService catalogService,
                          VoucherService voucherService,
                          FlashSaleService flashSaleService,
                          @org.springframework.beans.factory.annotation.Autowired(required = false) UserCartService userCartService) {
        this.catalogService = catalogService;
        this.voucherService = voucherService;
        this.flashSaleService = flashSaleService;
        this.userCartService = userCartService;
    }

    public CartController(ShopCatalogService catalogService,
                          VoucherService voucherService,
                          FlashSaleService flashSaleService) {
        this(catalogService, voucherService, flashSaleService, null);
    }

    public CartController(ShopCatalogService catalogService, VoucherService voucherService) {
        this(catalogService, voucherService, null, null);
    }

    @GetMapping({"/cart", "/cart/"})
    public String viewCart(Model model, HttpSession session) {
        List<ShopCartItem> items = refreshCartItems(session);
        BigDecimal subtotal = computeSubtotal(items);
        BigDecimal discount = BigDecimal.ZERO;
        String appliedCode = getSessionVoucherCode(session);

        if (!appliedCode.isEmpty() && subtotal.signum() > 0) {
            User loggedIn = getLoggedInUser(session);
            Integer userId = loggedIn != null ? loggedIn.getId() : null;
            VoucherService.VoucherValidationResult vr = voucherService.validateForOrder(appliedCode, subtotal, userId, null);
            if (vr == null) {
                vr = voucherService.validateForOrder(appliedCode, subtotal);
            }
            if (vr != null && vr.isValid()) {
                discount = vr.getDiscountAmount();
                appliedCode = vr.getVoucher().getCode();
            } else {
                session.removeAttribute(constant.APPLIED_VOUCHER_SESSION);
                appliedCode = "";
            }
        } else if (subtotal.signum() <= 0) {
            session.removeAttribute(constant.APPLIED_VOUCHER_SESSION);
            appliedCode = "";
        }

        BigDecimal finalTotal = subtotal.subtract(discount).max(BigDecimal.ZERO);
        BigDecimal flashSavings = computeFlashSavings(items);
        model.addAttribute("cartItems", items);
        model.addAttribute("subtotal", subtotal);
        model.addAttribute("discountAmount", discount);
        model.addAttribute("flashSavings", flashSavings);
        model.addAttribute("totalSavings", flashSavings.add(discount));
        model.addAttribute("finalTotal", finalTotal);
        model.addAttribute("appliedVoucherCode", appliedCode);
        model.addAttribute("cartCount", computeTotalQty(items));
        model.addAttribute("activeNav", "cart");
        model.addAttribute("vouchers", voucherService.findActivePublicVouchers());
        transferFlash(model, session);
        return "shop/shop-cart";
    }

    @PostMapping("/cart/add")
    public String addForm(@RequestParam int productId,
                          @RequestParam(defaultValue = "1") int qty,
                          @RequestParam(defaultValue = "false") boolean buyNow,
                          @RequestParam(required = false, defaultValue = "") String selectedStorage,
                          @RequestParam(required = false, defaultValue = "") String selectedColor,
                          HttpSession session) {
        try {
            addOrIncreaseItem(session, productId, Math.max(1, qty), selectedStorage, selectedColor);
            session.setAttribute(constant.MSG_SUCCESS, "Đã thêm sản phẩm vào giỏ hàng.");
            return buyNow ? "redirect:/checkout" : "redirect:/cart";
        } catch (IllegalArgumentException | IllegalStateException ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
            return "redirect:/shop/product/" + productId;
        }
    }

    @PostMapping("/cart/update")
    public String updateForm(@RequestParam int productId,
                             @RequestParam int qty,
                             HttpSession session) {
        try {
            updateItemQty(session, productId, qty);
            session.setAttribute(constant.MSG_SUCCESS, "Đã cập nhật giỏ hàng.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            session.setAttribute(constant.MSG_ERROR, ex.getMessage());
        }
        return "redirect:/cart";
    }

    @PostMapping("/cart/remove")
    public String removeForm(@RequestParam int productId, HttpSession session) {
        Map<Integer, ShopCartItem> cart = getCartMap(session);
        ShopCartItem removed = cart.remove(productId);
        releaseCartItemFlashHolds(removed);
        persistSessionCartIfLoggedIn(session);
        session.setAttribute(constant.MSG_SUCCESS, "Đã xóa sản phẩm khỏi giỏ hàng.");
        return "redirect:/cart";
    }

    @PostMapping("/cart/clear")
    public String clearCartForm(HttpSession session) {
        clearCartAndReleaseHolds(session);
        session.setAttribute(constant.MSG_SUCCESS, "Đã xóa toàn bộ sản phẩm trong giỏ hàng và hoàn lại các suất Flash Sale đang giữ.");
        return "redirect:/cart";
    }

    @PostMapping("/api/shop/cart/clear")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> apiClearCart(HttpSession session) {
        clearCartAndReleaseHolds(session);
        return ResponseEntity.ok(ApiResponse.ok("Đã xóa toàn bộ giỏ hàng.", buildCartSummaryPayload(List.of())));
    }

    @GetMapping("/api/shop/flash-sale/status")
    @ResponseBody
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> apiFlashSaleStatus() {
        List<Map<String, Object>> out = new ArrayList<>();
        if (flashSaleService != null) {
            flashSaleService.releaseExpiredHoldsAt(System.currentTimeMillis());
            for (ShopProductView v : flashSaleService.findConfiguredFlashSales()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("productId", v.getProduct().getId());
                row.put("remaining", v.getFlashSaleRemaining());
                row.put("total", v.getFlashSaleQty());
                row.put("sold", v.getFlashSaleSold());
                row.put("soldOut", v.isFlashSaleSoldOut() || !v.isInStock());
                row.put("soldPercent", v.getFlashSaleSoldPercent());
                out.add(row);
            }
        }
        return ResponseEntity.ok(ApiResponse.ok(out));
    }

    private void clearCartAndReleaseHolds(HttpSession session) {
        Map<Integer, ShopCartItem> cart = getCartMap(session);
        for (ShopCartItem it : new ArrayList<>(cart.values())) {
            releaseCartItemFlashHolds(it);
        }
        cart.clear();
        if (session != null) {
            session.removeAttribute(constant.APPLIED_VOUCHER_SESSION);
            User u = getLoggedInUser(session);
            if (u != null && userCartService != null) {
                userCartService.clearUserCart(u.getId());
            }
        }
    }

    /**
     * Lưu giỏ hàng hiện tại vào DB và giải phóng suất giữ Flash Sale tạm 15p trước khi đăng xuất.
     * Nhờ đó khách đăng nhập lại vẫn giữ nguyên toàn bộ sản phẩm đã chọn, mà không khóa suất Flash Sale khi đã thoát.
     */
    public void saveAndReleaseHoldsOnLogout(HttpSession session) {
        if (session == null) return;
        Map<Integer, ShopCartItem> cart = getExistingCartMapOrNull(session);
        User u = getLoggedInUser(session);
        if (u != null && userCartService != null && cart != null) {
            userCartService.saveUserCart(u.getId(), cart.values(), getSessionVoucherCode(session));
        }
        if (cart != null) {
            for (ShopCartItem it : new ArrayList<>(cart.values())) {
                releaseCartItemFlashHolds(it);
            }
        }
    }

    /**
     * Khôi phục giỏ hàng đã lưu trong DB của tài khoản khi đăng nhập và gộp thông minh với giỏ vãng lai (nếu có).
     */
    @SuppressWarnings("unchecked")
    public void hydrateUserCartOnLogin(HttpSession newSession, User user, Object guestCartObj, Object guestVoucherObj) {
        if (newSession == null) return;
        Map<Integer, ShopCartItem> merged = new LinkedHashMap<>();
        String resolvedVoucher = "";

        if (user != null && userCartService != null) {
            UserCartService.SavedCartSnapshot snap = userCartService.loadUserCart(user.getId());
            for (UserCartItem row : snap.getItems()) {
                ShopProductView view = catalogService.getProductView(row.getProductId());
                if (view == null || view.getAvailableQty() <= 0) continue;
                int qty = Math.min(Math.max(1, row.getQty() != null ? row.getQty() : 1), view.getAvailableQty());
                String normStorage = normalizeSelectedStorage(view, row.getSelectedStorage());
                String normColor = normalizeSelectedColor(view, row.getSelectedColor());
                BigDecimal effPrice = resolveEffectiveUnitPrice(view, normStorage);
                String effImg = resolveEffectiveColorImage(view, normColor);
                ShopCartItem item = new ShopCartItem(
                        row.getProductId(),
                        view.getProduct().getCode(),
                        view.getProduct().getName(),
                        effImg,
                        effPrice,
                        qty,
                        view.getAvailableQty(),
                        view.getWarrantyMonths()
                );
                item.setSelectedStorage(normStorage);
                item.setSelectedColor(normColor);
                item.setVariantPriceDelta(effPrice.subtract(view.getSellPrice()));
                merged.put(row.getProductId(), item);
            }
            if (!snap.getAppliedVoucherCode().isEmpty()) {
                resolvedVoucher = snap.getAppliedVoucherCode();
            }
        }

        if (guestCartObj instanceof Map) {
            Map<Integer, ShopCartItem> guestCart = (Map<Integer, ShopCartItem>) guestCartObj;
            for (Map.Entry<Integer, ShopCartItem> entry : guestCart.entrySet()) {
                Integer pid = entry.getKey();
                ShopCartItem gItem = entry.getValue();
                if (pid == null || gItem == null || gItem.getQty() <= 0) continue;
                ShopProductView view = catalogService.getProductView(pid);
                if (view == null || view.getAvailableQty() <= 0) continue;
                ShopCartItem existing = merged.get(pid);
                if (existing == null) {
                    gItem.setQty(Math.min(gItem.getQty(), view.getAvailableQty()));
                    merged.put(pid, gItem);
                } else {
                    int combinedQty = Math.min(existing.getQty() + gItem.getQty(), view.getAvailableQty());
                    if (gItem.isFlashHoldActive()) {
                        // A saved regular cart must not increase the quantity of a guest reservation.
                        merged.put(pid, gItem);
                    } else {
                        existing.setQty(combinedQty);
                    }
                }
            }
        }

        if (guestVoucherObj != null && !String.valueOf(guestVoucherObj).trim().isEmpty()) {
            resolvedVoucher = String.valueOf(guestVoucherObj).trim().toUpperCase();
        }

        newSession.setAttribute(constant.CART_SESSION, merged);
        newSession.setAttribute(CART_DB_HYDRATED_ATTR, Boolean.TRUE);
        if (!resolvedVoucher.isEmpty()) {
            newSession.setAttribute(constant.APPLIED_VOUCHER_SESSION, resolvedVoucher);
        } else {
            newSession.removeAttribute(constant.APPLIED_VOUCHER_SESSION);
        }

        if (user != null && userCartService != null && !merged.isEmpty()) {
            userCartService.saveUserCart(user.getId(), merged.values(), resolvedVoucher);
        }
    }

    /**
     * Xóa sạch cả giỏ Session lẫn giỏ DB ngay khi khách đặt hàng thành công.
     */
    public void clearUserCartAfterOrder(HttpSession session, Integer userId) {
        if (session != null) {
            session.removeAttribute(constant.CART_SESSION);
            session.removeAttribute(constant.APPLIED_VOUCHER_SESSION);
            session.setAttribute(CART_DB_HYDRATED_ATTR, Boolean.TRUE);
        }
        if (userId != null && userCartService != null) {
            userCartService.clearUserCart(userId);
        }
    }

    private User getLoggedInUser(HttpSession session) {
        if (session == null) return null;
        Object raw = session.getAttribute(constant.userInf);
        return (raw instanceof User) ? (User) raw : null;
    }

    @SuppressWarnings("unchecked")
    private Map<Integer, ShopCartItem> getExistingCartMapOrNull(HttpSession session) {
        if (session == null) return null;
        Object raw = session.getAttribute(constant.CART_SESSION);
        return (raw instanceof Map) ? (Map<Integer, ShopCartItem>) raw : null;
    }

    private void persistSessionCartIfLoggedIn(HttpSession session) {
        if (session == null || userCartService == null) return;
        User u = getLoggedInUser(session);
        if (u == null) return;
        Map<Integer, ShopCartItem> cart = getExistingCartMapOrNull(session);
        userCartService.saveUserCart(u.getId(), cart != null ? cart.values() : List.of(), getSessionVoucherCode(session));
    }

    @GetMapping("/api/shop/cart/summary")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> apiCartSummary(HttpSession session) {
        List<ShopCartItem> items = refreshCartItems(session);
        return ResponseEntity.ok(ApiResponse.ok(buildCartSummaryPayload(items)));
    }

    @PostMapping("/api/shop/flash-sale/buy")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> apiBuyFlashSale(@RequestBody Map<String, Object> body,
                                                                            HttpSession session) {
        int productId = parseInt(body.get("productId"), 0);
        int qty = Math.max(1, parseInt(body.get("qty"), 1));
        String requestedColor = body.get("selectedColor") != null ? String.valueOf(body.get("selectedColor")).trim() : "";
        if (flashSaleService == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Dịch vụ Flash Sale chưa sẵn sàng."));
        }
        try {
            ShopProductView view = catalogService.getProductView(productId);
            if (view == null) throw new IllegalArgumentException("Sản phẩm không tồn tại.");
            String storage = Objects.toString(body.get("selectedStorage"), "").trim();
            if (!storage.isEmpty() && !storage.equalsIgnoreCase(view.getDefaultStorageLabel())) {
                throw new IllegalArgumentException("Flash Sale chỉ áp dụng cho dung lượng mặc định của sản phẩm.");
            }
            refreshCartItems(session);
            Map<Integer, ShopCartItem> cart = getCartMap(session);
            ShopCartItem existing = cart.get(productId);
            int oldQty = existing == null ? 0 : existing.getQty();
            boolean addingToHold = existing != null && existing.isFlashHoldActive();
            int nextQty = addingToHold ? oldQty + qty : Math.max(oldQty, qty);
            if (nextQty < qty || nextQty > view.getAvailableQty()) {
                throw new IllegalStateException("Số lượng trong giỏ và số lượng mới vượt tồn kho.");
            }
            String existingStorage = (existing != null && existing.getSelectedStorage() != null)
                    ? existing.getSelectedStorage() : "";
            if (existing != null && !existingStorage.isBlank()
                    && !existingStorage.equalsIgnoreCase(view.getDefaultStorageLabel())) {
                throw new IllegalArgumentException("Giỏ hàng đã có dung lượng khác. Vui lòng kiểm tra giỏ trước khi giữ suất.");
            }
            String normColor = normalizeSelectedColor(view, requestedColor);
            if (existing != null && !requestedColor.isEmpty() && !normColor.equals(existing.getSelectedColor())) {
                throw new IllegalArgumentException("Giỏ hàng đã có màu khác của sản phẩm này. Vui lòng kiểm tra lại.");
            }
            String effectiveImg = resolveEffectiveColorImage(view, normColor);
            // Reclaim an expired deal on the existing line without adding the same item twice.
            int toReserve = addingToHold ? qty : nextQty;
            FlashSaleService.FlashClaimResult claim = flashSaleService.claimFlashSaleStrict(productId, toReserve);
            if (existing == null) {
                ShopCartItem item = new ShopCartItem(
                        productId,
                        view.getProduct().getCode(),
                        view.getProduct().getName(),
                        effectiveImg,
                        claim.getEffectivePrice(),
                        nextQty,
                        view.getAvailableQty(),
                        view.getWarrantyMonths()
                );
                item.setSelectedStorage(view.getDefaultStorageLabel());
                item.setSelectedColor(normColor);
                item.setVariantPriceDelta(claim.getEffectivePrice().subtract(view.getSellPrice()));
                item.setFlashClaimed(true);
                item.setFlashHoldExpiresAtEpochMs(claim.getHoldExpiresAtEpochMs());
                item.addFlashHoldToken(claim.getHoldToken());
                cart.put(productId, item);
            } else {
                existing.setQty(nextQty);
                if (!requestedColor.isEmpty()) {
                    existing.setSelectedColor(normColor);
                    existing.setImgUrl(effectiveImg);
                }
                existing.setUnitPrice(claim.getEffectivePrice());
                existing.setVariantPriceDelta(claim.getEffectivePrice().subtract(view.getSellPrice()));
                existing.setFlashClaimed(true);
                updateHoldDeadline(existing, claim);
                existing.addFlashHoldToken(claim.getHoldToken());
                existing.setAvailableStock(view.getAvailableQty());
            }

            persistSessionCartIfLoggedIn(session);
            List<ShopCartItem> items = refreshCartItems(session);
            int soldPct = claim.getTotalQty() > 0
                    ? (int) Math.round(claim.getSoldQty() * 100.0 / claim.getTotalQty())
                    : 100;
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("productId", productId);
            data.put("remaining", claim.getRemainingQty());
            data.put("total", claim.getTotalQty());
            data.put("sold", claim.getSoldQty());
            data.put("soldOut", claim.isSoldOut());
            data.put("soldPercent", Math.min(100, soldPct));
            data.put("flashPrice", claim.getEffectivePrice());
            data.put("holdMinutes", FlashSaleService.HOLD_DURATION_MINUTES);
            data.put("holdExpiresAt", claim.getHoldExpiresAtEpochMs());
            data.put("holdToken", claim.getHoldToken());
            data.put("cart", buildCartSummaryPayload(items));

            String msg = claim.isSoldOut()
                    ? "Đã giữ suất cuối cùng (tối đa " + FlashSaleService.HOLD_DURATION_MINUTES + " phút)! Sản phẩm này hiện đã bán hết số lượng Flash Sale."
                    : "Đã giữ 1 suất Flash Sale trong tối đa " + FlashSaleService.HOLD_DURATION_MINUTES + " phút! Chỉ còn " + claim.getRemainingQty() + " suất.";
            return ResponseEntity.ok(ApiResponse.ok(msg, data));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
        }
    }

    @PostMapping("/api/shop/cart/add")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> apiAddToCart(@RequestBody Map<String, Object> body,
                                                                         HttpSession session) {
        int productId = parseInt(body.get("productId"), 0);
        int qty = Math.max(1, parseInt(body.get("qty"), 1));
        String selectedStorage = body.get("selectedStorage") != null ? String.valueOf(body.get("selectedStorage")).trim() : "";
        String selectedColor = body.get("selectedColor") != null ? String.valueOf(body.get("selectedColor")).trim() : "";
        try {
            addOrIncreaseItem(session, productId, qty, selectedStorage, selectedColor);
            List<ShopCartItem> items = refreshCartItems(session);
            return ResponseEntity.ok(ApiResponse.ok("Đã thêm vào giỏ hàng!", buildCartSummaryPayload(items)));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
        }
    }

    @PostMapping("/api/shop/cart/update")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> apiUpdateCart(@RequestBody Map<String, Object> body,
                                                                          HttpSession session) {
        int productId = parseInt(body.get("productId"), 0);
        int qty = parseInt(body.get("qty"), 0);
        try {
            updateItemQty(session, productId, qty);
            List<ShopCartItem> items = refreshCartItems(session);
            return ResponseEntity.ok(ApiResponse.ok("Đã cập nhật số lượng.", buildCartSummaryPayload(items)));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
        }
    }

    @PostMapping("/api/shop/cart/remove")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> apiRemoveFromCart(@RequestBody Map<String, Object> body,
                                                                              HttpSession session) {
        int productId = parseInt(body.get("productId"), 0);
        Map<Integer, ShopCartItem> cart = getCartMap(session);
        ShopCartItem removed = cart.remove(productId);
        releaseCartItemFlashHolds(removed);
        persistSessionCartIfLoggedIn(session);
        List<ShopCartItem> items = refreshCartItems(session);
        return ResponseEntity.ok(ApiResponse.ok("Đã xóa khỏi giỏ hàng.", buildCartSummaryPayload(items)));
    }

    @PostMapping("/api/shop/voucher/apply")
    @ResponseBody
    public ResponseEntity<ApiResponse<Map<String, Object>>> apiApplyVoucher(@RequestBody Map<String, Object> body,
                                                                            HttpSession session) {
        String code = body.get("code") != null ? String.valueOf(body.get("code")).trim() : "";
        List<ShopCartItem> items = refreshCartItems(session);
        BigDecimal subtotal = computeSubtotal(items);
        if (subtotal.compareTo(BigDecimal.ZERO) <= 0) {
            session.removeAttribute(constant.APPLIED_VOUCHER_SESSION);
            return ResponseEntity.badRequest().body(ApiResponse.error("Giỏ hàng đang trống."));
        }
        boolean chooseBest = Boolean.TRUE.equals(body.get("best"));
        if (code.isEmpty() && !chooseBest) {
            session.removeAttribute(constant.APPLIED_VOUCHER_SESSION);
            persistSessionCartIfLoggedIn(session);
            Map<String, Object> reset = new LinkedHashMap<>();
            reset.put("code", "");
            reset.put("subtotal", subtotal);
            reset.put("discountAmount", BigDecimal.ZERO);
            reset.put("finalTotal", subtotal);
            return ResponseEntity.ok(ApiResponse.ok("Đã gỡ mã giảm giá.", reset));
        }

        User loggedIn = getLoggedInUser(session);
        Integer userId = loggedIn != null ? loggedIn.getId() : null;
        String phone = body.get("phone") != null ? String.valueOf(body.get("phone")).trim() : null;
        if (chooseBest) {
            VoucherService.VoucherValidationResult best = voucherService.bestForCart(subtotal, userId, phone);
            if (!best.isValid()) return ResponseEntity.badRequest().body(ApiResponse.error(best.getMessage()));
            code = best.getVoucher().getCode();
        }
        VoucherService.VoucherValidationResult vr = voucherService.validateForOrder(code, subtotal, userId, phone);
        if (vr == null) {
            vr = voucherService.validateForOrder(code, subtotal);
        }
        if (!vr.isValid()) {
            return ResponseEntity.badRequest().body(ApiResponse.error(vr.getMessage()));
        }

        String normalizedCode = vr.getVoucher().getCode();
        session.setAttribute(constant.APPLIED_VOUCHER_SESSION, normalizedCode);
        persistSessionCartIfLoggedIn(session);

        BigDecimal finalTotal = subtotal.subtract(vr.getDiscountAmount()).max(BigDecimal.ZERO);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("code", normalizedCode);
        data.put("name", vr.getVoucher().getName());
        data.put("subtotal", subtotal);
        data.put("discountAmount", vr.getDiscountAmount());
        data.put("finalTotal", finalTotal);
        return ResponseEntity.ok(ApiResponse.ok(vr.getMessage(), data));
    }

    public String getSessionVoucherCode(HttpSession session) {
        if (session == null) return "";
        Object raw = session.getAttribute(constant.APPLIED_VOUCHER_SESSION);
        return raw != null ? String.valueOf(raw).trim().toUpperCase() : "";
    }

    public List<ShopCartItem> refreshCartItems(HttpSession session) {
        if (flashSaleService != null) {
            flashSaleService.releaseExpiredHoldsAt(System.currentTimeMillis());
        }
        if (session != null && userCartService != null && !Boolean.TRUE.equals(session.getAttribute(CART_DB_HYDRATED_ATTR))) {
            User loggedIn = getLoggedInUser(session);
            if (loggedIn != null) {
                Map<Integer, ShopCartItem> current = getExistingCartMapOrNull(session);
                if (current == null || current.isEmpty()) {
                    hydrateUserCartOnLogin(session, loggedIn, null, session.getAttribute(constant.APPLIED_VOUCHER_SESSION));
                } else {
                    session.setAttribute(CART_DB_HYDRATED_ATTR, Boolean.TRUE);
                }
            }
        }
        Map<Integer, ShopCartItem> cart = getCartMap(session);
        List<ShopCartItem> refreshed = new ArrayList<>();
        Iterator<Map.Entry<Integer, ShopCartItem>> it = cart.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, ShopCartItem> entry = it.next();
            ShopProductView view = catalogService.getProductView(entry.getKey());
            if (view == null) {
                releaseCartItemFlashHolds(entry.getValue());
                it.remove();
                continue;
            }
            ShopCartItem ci = entry.getValue();
            ci.setProductCode(view.getProduct().getCode());
            ci.setProductName(ci.hasVariant() ? view.cartModelName() : view.getProduct().getName());

            // Kiểm tra giới hạn giữ suất Flash Sale tối đa 15 phút
            boolean holdStillValid = false;
            if (ci.isFlashClaimed()) {
                boolean timeValid = ci.isFlashHoldActive();
                boolean serverValid = (flashSaleService == null)
                        || flashSaleService.heldPrice(ci.getFlashHoldTokens(), ci.getProductId(), ci.getQty()) != null;
                if (timeValid && serverValid) {
                    holdStillValid = true;
                } else {
                    releaseCartItemFlashHolds(ci);
                    ci.clearFlashHold();
                    if (session != null && session.getAttribute(constant.MSG_ERROR) == null) {
                        session.setAttribute(constant.MSG_ERROR,
                                "Suất giữ Flash Sale (tối đa " + FlashSaleService.HOLD_DURATION_MINUTES
                                        + " phút) cho \"" + view.getProduct().getName()
                                        + "\" đã hết hạn. Giá đã cập nhật lại theo giá niêm yết.");
                    }
                }
            }

            BigDecimal effectivePrice;
            if (holdStillValid && ci.getUnitPrice().compareTo(BigDecimal.ZERO) > 0) {
                effectivePrice = ci.getUnitPrice();
            } else {
                try {
                    effectivePrice = resolveEffectiveUnitPrice(view, ci.getSelectedStorage());
                } catch (IllegalArgumentException unavailable) {
                    it.remove();
                    session.setAttribute(constant.MSG_ERROR, unavailable.getMessage());
                    continue;
                }
            }
            String effectiveImg = resolveEffectiveColorImage(view, ci.getSelectedColor());
            ci.setImgUrl(effectiveImg);
            ci.setUnitPrice(effectivePrice);
            ci.setVariantPriceDelta(effectivePrice.subtract(view.getSellPrice()));
            ci.setAvailableStock(view.getAvailableQty());
            ci.setWarrantyMonths(view.getWarrantyMonths());
            if (view.getAvailableQty() > 0 && ci.getQty() > view.getAvailableQty()) {
                if (holdStillValid && flashSaleService != null) {
                    flashSaleService.reduceHoldQty(ci.getFlashHoldTokens(), ci.getQty() - view.getAvailableQty());
                }
                ci.setQty(view.getAvailableQty());
            }
            refreshed.add(ci);
        }
        return refreshed;
    }

    private void updateHoldDeadline(ShopCartItem item, FlashSaleService.FlashClaimResult claim) {
        long previous = item.getFlashHoldExpiresAtEpochMs();
        long deadline = claim.getHoldExpiresAtEpochMs();
        item.setFlashHoldExpiresAtEpochMs(previous > 0 ? Math.min(previous, deadline) : deadline);
    }

    private void releaseCartItemFlashHolds(ShopCartItem item) {
        if (item == null || flashSaleService == null) return;
        for (String token : new ArrayList<>(item.getFlashHoldTokens())) {
            flashSaleService.releaseHold(token);
        }
    }

    private void addOrIncreaseItem(HttpSession session, int productId, int addQty,
                                   String selectedStorage, String selectedColor) {
        addOrIncreaseItem(session, productId, addQty, selectedStorage, selectedColor, catalogService.getProductView(productId));
    }

    private void addOrIncreaseItem(HttpSession session, int productId, int addQty,
                                   String selectedStorage, String selectedColor, ShopProductView view) {
        if (view == null) {
            throw new IllegalArgumentException("Sản phẩm không tồn tại.");
        }
        if (view.getAvailableQty() <= 0) {
            throw new IllegalStateException("Sản phẩm \"" + view.getProduct().getName() + "\" hiện đang tạm hết hàng.");
        }

        String normStorage = normalizeSelectedStorage(view, selectedStorage);
        String normColor = normalizeSelectedColor(view, selectedColor);
        BigDecimal effectivePrice = resolveEffectiveUnitPrice(view, normStorage);
        BigDecimal priceDelta = effectivePrice.subtract(view.getSellPrice());
        String effectiveImg = resolveEffectiveColorImage(view, normColor);

        Map<Integer, ShopCartItem> cart = getCartMap(session);
        ShopCartItem existing = cart.get(productId);
        int previousQty = existing == null ? 0 : existing.getQty();
        if (existing != null) {
            if ((selectedStorage != null && !selectedStorage.isBlank() && !normStorage.equals(existing.getSelectedStorage()))
                    || (selectedColor != null && !selectedColor.isBlank() && !normColor.equals(existing.getSelectedColor()))) {
                throw new IllegalArgumentException("Giỏ hàng đã có phiên bản khác. Hãy xóa phiên bản cũ trước khi đổi.");
            }
            normStorage = existing.getSelectedStorage();
            normColor = existing.getSelectedColor();
        }
        int targetQty = previousQty + addQty;
        if (addQty > view.getAvailableQty() - previousQty) {
            throw new IllegalStateException("Chỉ còn " + view.getAvailableQty() + " sản phẩm trong kho.");
        }

        if (existing == null) {
            ShopCartItem item = new ShopCartItem(
                    productId,
                    view.getProduct().getCode(),
                    view.getProduct().getName(),
                    effectiveImg,
                    effectivePrice,
                    targetQty,
                    view.getAvailableQty(),
                    view.getWarrantyMonths()
            );
            item.setSelectedStorage(normStorage);
            item.setSelectedColor(normColor);
            item.setVariantPriceDelta(priceDelta);
            cart.put(productId, item);
        } else {
            if (existing.isFlashHoldActive() && flashSaleService != null) {
                FlashSaleService.FlashClaimResult extraClaim = flashSaleService.claimFlashSaleStrict(productId, addQty);
                existing.setQty(targetQty);
                existing.addFlashHoldToken(extraClaim.getHoldToken());
                updateHoldDeadline(existing, extraClaim);
                existing.setUnitPrice(extraClaim.getEffectivePrice());
                existing.setVariantPriceDelta(extraClaim.getEffectivePrice().subtract(view.getSellPrice()));
                if (!normColor.isEmpty()) {
                    existing.setSelectedColor(normColor);
                    existing.setImgUrl(resolveEffectiveColorImage(view, existing.getSelectedColor()));
                }
                existing.setAvailableStock(view.getAvailableQty());
            } else {
                existing.setQty(targetQty);
                if (!normStorage.isEmpty()) existing.setSelectedStorage(normStorage);
                if (!normColor.isEmpty()) existing.setSelectedColor(normColor);
                BigDecimal updatedPrice = resolveEffectiveUnitPrice(view, existing.getSelectedStorage());
                existing.setUnitPrice(updatedPrice);
                existing.setVariantPriceDelta(updatedPrice.subtract(view.getSellPrice()));
                existing.setImgUrl(resolveEffectiveColorImage(view, existing.getSelectedColor()));
                existing.setAvailableStock(view.getAvailableQty());
            }
        }
        persistSessionCartIfLoggedIn(session);
    }

    private String normalizeSelectedStorage(ShopProductView view, String requested) {
        if (requested == null || requested.trim().isEmpty()) {
            return view.getDefaultStorageLabel();
        }
        String req = requested.trim();
        for (Map<String, Object> opt : view.getStorageOptions()) {
            String lbl = String.valueOf(opt.get("label"));
            if (lbl.equalsIgnoreCase(req)) return lbl;
        }
        return view.getDefaultStorageLabel();
    }

    private String normalizeSelectedColor(ShopProductView view, String requested) {
        if (requested == null || requested.trim().isEmpty()) {
            return view.getDefaultColorName();
        }
        String req = requested.trim();
        for (Map<String, Object> opt : view.getColorOptions()) {
            String name = String.valueOf(opt.get("name"));
            if (name.equalsIgnoreCase(req)) return name;
        }
        return view.getDefaultColorName();
    }

    private BigDecimal resolveEffectiveUnitPrice(ShopProductView view, String storageLabel) {
        return view.priceForStorage(storageLabel);
    }

    private String resolveEffectiveColorImage(ShopProductView view, String colorName) {
        if (colorName != null && !colorName.trim().isEmpty()) {
            for (Map<String, Object> opt : view.getColorOptions()) {
                if (String.valueOf(opt.get("name")).equalsIgnoreCase(colorName.trim())) {
                    String img = String.valueOf(opt.get("imgUrl"));
                    if (img != null && !img.isEmpty()) return img;
                }
            }
        }
        return view.getProduct().getImgUrl();
    }

    private void updateItemQty(HttpSession session, int productId, int qty) {
        Map<Integer, ShopCartItem> cart = getCartMap(session);
        if (qty <= 0) {
            ShopCartItem removed = cart.remove(productId);
            releaseCartItemFlashHolds(removed);
            persistSessionCartIfLoggedIn(session);
            return;
        }
        ShopProductView view = catalogService.getProductView(productId);
        if (view == null) {
            ShopCartItem removed = cart.remove(productId);
            releaseCartItemFlashHolds(removed);
            persistSessionCartIfLoggedIn(session);
            throw new IllegalArgumentException("Sản phẩm không tồn tại.");
        }
        if (qty > view.getAvailableQty()) {
            throw new IllegalStateException("Số lượng vượt tồn kho khả dụng (còn " + view.getAvailableQty() + " chiếc).");
        }
        ShopCartItem item = cart.get(productId);
        if (item != null) {
            int oldQty = item.getQty();
            if (item.isFlashHoldActive() && flashSaleService != null && qty != oldQty) {
                if (qty > oldQty) {
                    int delta = qty - oldQty;
                    FlashSaleService.FlashClaimResult extraClaim = flashSaleService.claimFlashSaleStrict(productId, delta);
                    item.addFlashHoldToken(extraClaim.getHoldToken());
                    updateHoldDeadline(item, extraClaim);
                    item.setUnitPrice(extraClaim.getEffectivePrice());
                    item.setVariantPriceDelta(extraClaim.getEffectivePrice().subtract(view.getSellPrice()));
                } else {
                    int releaseDelta = oldQty - qty;
                    flashSaleService.reduceHoldQty(item.getFlashHoldTokens(), releaseDelta);
                }
            }
            item.setQty(qty);
            item.setAvailableStock(view.getAvailableQty());
            if (!item.isFlashHoldActive()) {
                BigDecimal updatedPrice = resolveEffectiveUnitPrice(view, item.getSelectedStorage());
                item.setUnitPrice(updatedPrice);
                item.setVariantPriceDelta(updatedPrice.subtract(view.getSellPrice()));
            }
            persistSessionCartIfLoggedIn(session);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<Integer, ShopCartItem> getCartMap(HttpSession session) {
        Object raw = session.getAttribute(constant.CART_SESSION);
        if (raw instanceof Map) {
            return (Map<Integer, ShopCartItem>) raw;
        }
        Map<Integer, ShopCartItem> cart = new LinkedHashMap<>();
        session.setAttribute(constant.CART_SESSION, cart);
        return cart;
    }

    public int addFromOrderItem(HttpSession session, int productId, int desiredQty) {
        return addFromOrderItem(session, productId, desiredQty, null);
    }

    public int addFromOrderItem(HttpSession session, int productId, int desiredQty, String orderedName) {
        if (desiredQty <= 0) return 0;
        ShopProductView view = catalogService.getProductView(productId);
        if (view == null || view.getAvailableQty() <= 0) return 0;
        ShopCartItem current = getCartMap(session).get(productId);
        int available = view.getAvailableQty() - (current == null ? 0 : current.getQty());
        int quantity = Math.min(desiredQty, available);
        if (quantity <= 0) return 0;

        // Orders snapshot variants in the suffix written by OrderService.buildCleanVariantDisplayName.
        String storage = null;
        String color = null;
        if (orderedName != null && !orderedName.equalsIgnoreCase(view.getProduct().getName())
                && !orderedName.equalsIgnoreCase(view.cartModelName())) {
            int suffix = orderedName.lastIndexOf(" (");
            if (suffix < 0 || !orderedName.endsWith(")")) return 0;
            for (String value : orderedName.substring(suffix + 2, orderedName.length() - 1).split(" · ", -1)) {
                if (value.isBlank()) return 0;
                if (storage == null && value.equalsIgnoreCase(normalizeSelectedStorage(view, value))) {
                    storage = value;
                } else if (color == null && value.equalsIgnoreCase(normalizeSelectedColor(view, value))) {
                    color = value;
                } else {
                    return 0; // Never substitute a different option for a discontinued variant.
                }
            }
        }
        try {
            addOrIncreaseItem(session, productId, quantity,
                    storage == null ? view.getDefaultStorageLabel() : storage,
                    color == null ? view.getDefaultColorName() : color, view);
            return quantity;
        } catch (IllegalArgumentException | IllegalStateException unavailable) {
            // A conflicting cart variant or an unavailable flash allocation only skips this line.
            return 0;
        }
    }

    private Map<String, Object> buildCartSummaryPayload(List<ShopCartItem> items) {
        Map<String, Object> payload = new LinkedHashMap<>();
        List<Map<String, Object>> itemList = new ArrayList<>();
        for (ShopCartItem it : items) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("productId", it.getProductId());
            row.put("productCode", it.getProductCode());
            row.put("productName", it.getProductName());
            row.put("imgUrl", it.getImgUrl() != null ? it.getImgUrl() : "");
            row.put("unitPrice", it.getUnitPrice());
            row.put("qty", it.getQty());
            row.put("availableStock", it.getAvailableStock());
            row.put("lineTotal", it.getLineTotal());
            row.put("warrantyMonths", it.getWarrantyMonths());
            row.put("variantLabel", it.getVariantLabel());
            row.put("selectedStorage", it.getSelectedStorage());
            row.put("selectedColor", it.getSelectedColor());
            row.put("flashHoldActive", it.isFlashHoldActive());
            row.put("flashHoldExpiresAt", it.getFlashHoldExpiresAtEpochMs());
            row.put("flashHoldRemainingSeconds", it.getFlashHoldRemainingSeconds());
            itemList.add(row);
        }
        payload.put("totalQty", computeTotalQty(items));
        payload.put("subtotal", computeSubtotal(items));
        payload.put("flashSavings", computeFlashSavings(items));
        payload.put("itemCount", items.size());
        payload.put("items", itemList);
        return payload;
    }

    public BigDecimal computeFlashSavings(List<ShopCartItem> items) {
        BigDecimal saved = BigDecimal.ZERO;
        if (items == null) return saved;
        for (ShopCartItem it : items) {
            if (it != null && it.isFlashHoldActive() && it.getVariantPriceDelta().signum() < 0) {
                BigDecimal unitSaved = it.getVariantPriceDelta().abs();
                saved = saved.add(unitSaved.multiply(BigDecimal.valueOf(Math.max(1, it.getQty()))));
            }
        }
        return saved;
    }

    public BigDecimal computeSubtotal(List<ShopCartItem> items) {
        BigDecimal sum = BigDecimal.ZERO;
        for (ShopCartItem it : items) {
            sum = sum.add(it.getLineTotal());
        }
        return sum;
    }

    public int computeTotalQty(List<ShopCartItem> items) {
        int sum = 0;
        for (ShopCartItem it : items) {
            sum += Math.max(0, it.getQty());
        }
        return sum;
    }

    private int parseInt(Object val, int fallback) {
        if (val == null) return fallback;
        try {
            return Integer.parseInt(String.valueOf(val).trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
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
