package inventory.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import inventory.controller.CartController;
import inventory.dao.*;
import inventory.dao.entity.*;
import inventory.model.ShopCartItem;
import inventory.model.ShopProductView;
import inventory.security.FilterSystem;
import inventory.utils.constant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EcommerceOrderFlowTest {

    @Test
    void voucherCalculatesPercentWithCapAndRejectsBelowMinOrder() {
        VoucherDAO voucherDAO = Mockito.mock(VoucherDAO.class);
        VoucherService service = new VoucherService(voucherDAO);

        Voucher v = new Voucher();
        v.setId(1);
        v.setCode("APPLE10");
        v.setName("Giảm 10% tối đa 2 triệu");
        v.setDiscountType(Voucher.TYPE_PERCENT);
        v.setDiscountValue(new BigDecimal("10"));
        v.setMaxDiscount(new BigDecimal("2000000"));
        v.setMinOrderAmount(new BigDecimal("5000000"));
        v.setUsageLimit(50);
        v.setUsedCount(5);
        v.setStartDate(LocalDate.now().minusDays(1));
        v.setEndDate(LocalDate.now().plusDays(10));
        v.setActiveFlag(1);

        when(voucherDAO.findByCodeIgnoreCase("APPLE10")).thenReturn(List.of(v));

        // Đơn 30 triệu -> 10% là 3 triệu nhưng bị trần maxDiscount = 2 triệu
        VoucherService.VoucherValidationResult ok = service.validateForOrder("APPLE10", new BigDecimal("30000000"));
        assertTrue(ok.isValid());
        assertEquals(0, new BigDecimal("2000000").compareTo(ok.getDiscountAmount()));

        // Đơn 3 triệu < tối thiểu 5 triệu -> từ chối
        VoucherService.VoucherValidationResult low = service.validateForOrder("APPLE10", new BigDecimal("3000000"));
        assertFalse(low.isValid());
        assertEquals(0, BigDecimal.ZERO.compareTo(low.getDiscountAmount()));
    }

    @Test
    void orderPlaceApproveAndCancelRefundsStockAndVoucherCleanly() throws Exception {
        SalesOrderDAO orderDAO = Mockito.mock(SalesOrderDAO.class);
        productInfoDA0 productDAO = Mockito.mock(productInfoDA0.class);
        ProductinStockDAO stockDAO = Mockito.mock(ProductinStockDAO.class);
        UserDAO userDAO = Mockito.mock(UserDAO.class);
        VoucherService voucherService = Mockito.mock(VoucherService.class);
        InvoiceService invoiceService = Mockito.mock(InvoiceService.class);
        ProductinStockService stockService = Mockito.mock(ProductinStockService.class);
        HistoryDAO historyDAO = Mockito.mock(HistoryDAO.class);

        OrderService orderService = new OrderService(
                orderDAO, productDAO, stockDAO, userDAO,
                voucherService, invoiceService, stockService, historyDAO
        );

        User customer = new User();
        customer.setId(99);
        customer.setUserName("customer");
        customer.setName("Phạm Minh Anh");
        customer.setActiveFlag(1);

        ProductInfo iphone = new ProductInfo();
        iphone.setId(1);
        iphone.setCode("IP16PM-256-DT");
        iphone.setName("iPhone 16 Pro Max 256GB");
        iphone.setSellPrice(new BigDecimal("35000000"));
        iphone.setWarrantyMonths(12);
        iphone.setActiveFlag(1);

        ProductInStock stock = new ProductInStock();
        stock.setProduct(iphone);
        stock.setQty(10);
        stock.setPrice(new BigDecimal("31500000"));

        Voucher voucher = new Voucher();
        voucher.setCode("WELCOME500K");

        when(userDAO.findById(User.class, 99)).thenReturn(customer);
        when(productDAO.findById(ProductInfo.class, 1)).thenReturn(iphone);
        when(stockDAO.findByProperty("product.id", 1)).thenReturn(List.of(stock));
        when(orderDAO.findByOrderCode(anyString())).thenReturn(null);
        when(voucherService.validateForOrder(eq("WELCOME500K"), eq(new BigDecimal("70000000"))))
                .thenReturn(new VoucherService.VoucherValidationResult(true, "OK", voucher, new BigDecimal("500000")));

        // 1. Đặt hàng 2 chiếc iPhone với giá bán 35tr -> subtotal 70tr, giảm 500k -> total 69.5tr
        ShopCartItem cartItem = new ShopCartItem(1, "IP16PM-256-DT", "iPhone 16 Pro Max", "", BigDecimal.ONE, 2, 10, 12);
        SalesOrder placed = orderService.placeOrder(
                99, List.of(cartItem), "Phạm Minh Anh", "0909123456",
                "141 Chiến Thắng, Hà Nội", "Giao sáng", constant.PAY_VIETQR, "WELCOME500K"
        );
        placed.setId(501);

        assertEquals(constant.ORDER_PENDING, placed.getStatus());
        assertEquals(Boolean.FALSE, placed.getStockDeducted());
        assertEquals(0, new BigDecimal("70000000").compareTo(placed.getSubtotal()));
        assertEquals(0, new BigDecimal("69500000").compareTo(placed.getTotalAmount()));
        verify(voucherService, times(1)).incrementUsage(voucher);
        verify(orderDAO, times(1)).save(placed);

        // 2. Admin duyệt đơn -> phải gọi InvoiceService.saveInvoice (type=2 xuất kho) và đánh dấu stockDeducted=true
        when(orderDAO.findById(SalesOrder.class, 501)).thenReturn(placed);
        SalesOrder approved = orderService.approveOrder(501, "admin");

        assertEquals(constant.ORDER_APPROVED, approved.getStatus());
        assertEquals(Boolean.TRUE, approved.getStockDeducted());
        ArgumentCaptor<Invoice> invCaptor = ArgumentCaptor.forClass(Invoice.class);
        verify(invoiceService, times(1)).saveInvoice(invCaptor.capture());
        assertEquals(Integer.valueOf(constant.MSG_GOODS_ISSUES), invCaptor.getValue().getType());
        assertEquals(Integer.valueOf(2), invCaptor.getValue().getQty());

        // 3. Admin hủy đơn đã xuất kho -> phải hoàn kho +2, ghi History và hoàn lượt Voucher
        SalesOrder cancelled = orderService.cancelOrder(501, "Khách đổi ý", "admin", null);
        assertEquals(constant.ORDER_CANCELLED, cancelled.getStatus());
        assertEquals(Boolean.FALSE, cancelled.getStockDeducted());
        verify(stockService, times(1)).adjustStock(eq(iphone), eq(2), isNull(), eq(false));
        verify(historyDAO, times(1)).save(any(History.class));
        verify(voucherService, times(1)).decrementUsageByCode("WELCOME500K");
    }

    @Test
    void filterSystemIsolatesCustomerFromAdminRoutesAndPreservesRedirect() throws Exception {
        FilterSystem filter = new FilterSystem(new ObjectMapper());

        // Guest vào /checkout -> redirect /login?redirect=%2Fcheckout
        MockHttpServletRequest guestReq = new MockHttpServletRequest("GET", "/checkout");
        guestReq.setServletPath("/checkout");
        MockHttpServletResponse guestRes = new MockHttpServletResponse();
        assertFalse(filter.preHandle(guestReq, guestRes, new Object()));
        assertEquals("/login?redirect=%2Fcheckout", guestRes.getRedirectedUrl());

        // Customer đăng nhập -> vào /checkout được phép, vào /dashboard bị đẩy về /shop, gọi /api/ai/chat bị 403
        User cust = new User();
        cust.setId(5);
        cust.setUserName("customer");
        Role custRole = new Role();
        custRole.setRoleName(constant.ROLE_CUSTOMER);

        MockHttpSession session = new MockHttpSession();
        session.setAttribute(constant.userInf, cust);
        session.setAttribute(constant.roleName, custRole);

        MockHttpServletRequest checkoutReq = new MockHttpServletRequest("GET", "/checkout");
        checkoutReq.setServletPath("/checkout");
        checkoutReq.setSession(session);
        assertTrue(filter.preHandle(checkoutReq, new MockHttpServletResponse(), new Object()));

        MockHttpServletRequest dashReq = new MockHttpServletRequest("GET", "/dashboard");
        dashReq.setServletPath("/dashboard");
        dashReq.setSession(session);
        MockHttpServletResponse dashRes = new MockHttpServletResponse();
        assertFalse(filter.preHandle(dashReq, dashRes, new Object()));
        assertEquals("/shop", dashRes.getRedirectedUrl());

        MockHttpServletRequest aiReq = new MockHttpServletRequest("POST", "/api/ai/chat");
        aiReq.setServletPath("/api/ai/chat");
        aiReq.setSession(session);
        MockHttpServletResponse aiRes = new MockHttpServletResponse();
        assertFalse(filter.preHandle(aiReq, aiRes, new Object()));
        assertEquals(403, aiRes.getStatus());
    }

    @Test
    void warrantyLookupComputesExpiryAndVerifiesPhone() {
        ServiceTicketDAO ticketDAO = Mockito.mock(ServiceTicketDAO.class);
        SalesOrderDAO orderDAO = Mockito.mock(SalesOrderDAO.class);
        productInfoDA0 productDAO = Mockito.mock(productInfoDA0.class);
        UserDAO userDAO = Mockito.mock(UserDAO.class);
        ServiceTicketService service = new ServiceTicketService(ticketDAO, orderDAO, productDAO, userDAO);

        SalesOrder order = new SalesOrder();
        order.setOrderCode("DH-20261120-1001");
        order.setReceiverPhone("0909 123 456");
        order.setStatus(constant.ORDER_COMPLETED);
        order.setApprovedAt(Instant.now().minus(10, ChronoUnit.DAYS));
        order.setCreateDate(Instant.now().minus(11, ChronoUnit.DAYS));

        ProductInfo p = new ProductInfo();
        p.setId(1);
        SalesOrderItem item = new SalesOrderItem();
        item.setProduct(p);
        item.setProductCode("IP16PM-256-DT");
        item.setProductName("iPhone 16 Pro Max");
        item.setQty(1);
        item.setWarrantyMonths(12);
        order.addItem(item);

        when(orderDAO.findByOrderCode("DH-20261120-1001")).thenReturn(order);

        ServiceTicketService.WarrantyLookupResult ok = service.lookupWarranty("DH-20261120-1001", "0909123456");
        assertTrue(ok.isFound());
        assertEquals(1, ok.getItems().size());
        assertTrue(ok.getItems().get(0).isInWarranty());
        assertTrue(ok.getItems().get(0).getRemainingDays() > 300);

        ServiceTicketService.WarrantyLookupResult wrongPhone = service.lookupWarranty("DH-20261120-1001", "0988000000");
        assertFalse(wrongPhone.isFound());
    }

    @Test
    void cartPersistsAppliedVoucherInSessionAndValidatorRejectsNegativePricing() {
        ShopCatalogService catalogService = Mockito.mock(ShopCatalogService.class);
        VoucherService voucherService = Mockito.mock(VoucherService.class);
        inventory.controller.CartController cartController = new inventory.controller.CartController(catalogService, voucherService);

        ProductInfo iphone = new ProductInfo();
        iphone.setId(1);
        iphone.setCode("IP16PM-256-DT");
        iphone.setName("iPhone 16 Pro Max");
        iphone.setImgUrl("/img/products/ip16pm.jpg");

        inventory.model.ShopProductView view = new inventory.model.ShopProductView(
                iphone, "iPhone Series", 1, new BigDecimal("34990000"), 8, 12, 4.9, 5
        );
        when(catalogService.getProductView(1)).thenReturn(view);

        Voucher v = new Voucher();
        v.setCode("WELCOME500K");
        v.setName("Chào mừng 500K");
        when(voucherService.validateForOrder(eq("welcome500k"), eq(new BigDecimal("34990000"))))
                .thenReturn(new VoucherService.VoucherValidationResult(true, "Áp mã thành công", v, new BigDecimal("500000")));

        MockHttpSession session = new MockHttpSession();
        cartController.apiAddToCart(java.util.Map.of("productId", 1, "qty", 1), session);

        var applyRes = cartController.apiApplyVoucher(java.util.Map.of("code", "welcome500k"), session);
        assertEquals(200, applyRes.getStatusCodeValue());
        assertEquals("WELCOME500K", cartController.getSessionVoucherCode(session));

        var clearRes = cartController.apiApplyVoucher(java.util.Map.of("code", ""), session);
        assertEquals(200, clearRes.getStatusCodeValue());
        assertEquals("", cartController.getSessionVoucherCode(session));

        // ProductInfoValidator: negative sellPrice & warrantyMonths must be rejected
        ProductService productService = Mockito.mock(ProductService.class);
        inventory.validate.ProductInfoValidator validator = new inventory.validate.ProductInfoValidator(productService);
        Category cate = new Category();
        cate.setId(1);
        ProductInfo invalidProd = new ProductInfo();
        invalidProd.setCode("SKU-NEG");
        invalidProd.setName("Test SKU");
        invalidProd.setDescription("Mô tả");
        invalidProd.setCate(cate);
        invalidProd.setSellPrice(new BigDecimal("-1000"));
        invalidProd.setWarrantyMonths(-3);

        org.springframework.validation.BeanPropertyBindingResult errors =
                new org.springframework.validation.BeanPropertyBindingResult(invalidProd, "modelForm");
        validator.validate(invalidProd, errors);
        assertTrue(errors.hasFieldErrors("sellPrice"));
        assertTrue(errors.hasFieldErrors("warrantyMonths"));
    }

    @Test
    void catalogPriceRangeInStockFilterQuickSearchAndOrderReorderWorkCleanly() {
        productInfoDA0 productDAO = Mockito.mock(productInfoDA0.class);
        ProductinStockDAO stockDAO = Mockito.mock(ProductinStockDAO.class);
        CategoryDAO categoryDAO = Mockito.mock(CategoryDAO.class);
        ReviewService reviewService = Mockito.mock(ReviewService.class);

        Category iphoneCat = new Category();
        iphoneCat.setId(1);
        iphoneCat.setName("iPhone");
        Category accCat = new Category();
        accCat.setId(2);
        accCat.setName("Phụ kiện");

        ProductInfo p1 = new ProductInfo();
        p1.setId(10);
        p1.setCode("IP16PM");
        p1.setName("iPhone 16 Pro Max 256GB");
        p1.setCate(iphoneCat);
        p1.setSellPrice(new BigDecimal("34990000"));
        p1.setActiveFlag(1);

        ProductInfo p2 = new ProductInfo();
        p2.setId(11);
        p2.setCode("CHG20W");
        p2.setName("Củ sạc nhanh Apple 20W");
        p2.setCate(accCat);
        p2.setSellPrice(new BigDecimal("520000"));
        p2.setActiveFlag(1);

        ProductInfo p3 = new ProductInfo();
        p3.setId(12);
        p3.setCode("IP15-OOS");
        p3.setName("iPhone 15 128GB Hết Hàng");
        p3.setCate(iphoneCat);
        p3.setSellPrice(new BigDecimal("18990000"));
        p3.setActiveFlag(1);

        ProductInStock s1 = new ProductInStock();
        s1.setProduct(p1);
        s1.setQty(5);
        ProductInStock s2 = new ProductInStock();
        s2.setProduct(p2);
        s2.setQty(20);
        ProductInStock s3 = new ProductInStock();
        s3.setProduct(p3);
        s3.setQty(0);

        when(productDAO.findAll(anyString(), isNull(), isNull())).thenReturn(List.of(p1, p2, p3));
        when(stockDAO.findAll(anyString(), isNull(), isNull())).thenReturn(List.of(s1, s2, s3));
        when(reviewService.getAllProductRatingSummaries()).thenReturn(java.util.Map.of());

        ShopCatalogService catalog = new ShopCatalogService(productDAO, stockDAO, categoryDAO, reviewService);

        assertEquals(1, catalog.browseProducts("", null, "default", "over_30m", false).size());
        assertEquals(1, catalog.browseProducts("", null, "default", "under_5m", true).size());
        assertEquals(2, catalog.browseProducts("", null, "default", "", true).size());
        assertEquals(2, catalog.quickSearch("iphone", 6).size());

        // Test reorder clamping to available stock and Mini-Cart items payload
        ShopCatalogService mockCatalog = Mockito.mock(ShopCatalogService.class);
        VoucherService mockVoucher = Mockito.mock(VoucherService.class);
        inventory.controller.CartController cartController = new inventory.controller.CartController(mockCatalog, mockVoucher);
        inventory.model.ShopProductView v1 = new inventory.model.ShopProductView(p1, "iPhone", 1, p1.getSellPrice(), 3, 12, 5.0, 2);
        when(mockCatalog.getProductView(10)).thenReturn(v1);

        MockHttpSession session = new MockHttpSession();
        int added = cartController.addFromOrderItem(session, 10, 5); // desired 5, only 3 in stock
        assertEquals(3, added);
        var summaryRes = cartController.apiCartSummary(session);
        assertEquals(200, summaryRes.getStatusCodeValue());
        assertNotNull(summaryRes.getBody().getData().get("items"));

        // Verify ProductInfo multi-image gallery & structured spec parsing helpers
        p1.setImgUrl("/assets/img/products/iphone-16-pro-max.jpg");
        p1.setGalleryUrls("/assets/img/products/iphone-16-pro-max-2.jpg\n/assets/img/products/iphone-16-pro-max-3.jpg\n/assets/img/products/iphone-16-pro-max.jpg");
        p1.setDescription("Flagship Titan cao cấp.\n- Màn hình: 6.9 inch OLED 120Hz\n- Chip xử lý: Apple A18 Pro\nTrong hộp gồm cáp USB-C.");
        assertEquals(3, p1.getAllImages().size());
        assertEquals("/assets/img/products/iphone-16-pro-max-2.jpg", p1.getSecondaryImgUrl());
        assertEquals("Flagship Titan cao cấp.", p1.getShortSummary());
        assertEquals(2, p1.getSpecEntries().size());
        assertEquals("Màn hình", p1.getSpecEntries().get(0)[0]);
        assertEquals(2, p1.getDescriptionParagraphs().size());
    }

    @Test
    void productionSecurityHeadersHealthcheckAndSeoEndpointsWork() throws Exception {
        inventory.security.SecurityHeadersFilter secFilter = new inventory.security.SecurityHeadersFilter();
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/shop");
        req.setScheme("https");
        req.setServerName("shop.example.com");
        req.setServerPort(443);
        MockHttpServletResponse res = new MockHttpServletResponse();
        secFilter.doFilter(req, res, (r, s) -> {});
        assertEquals("nosniff", res.getHeader("X-Content-Type-Options"));
        assertEquals("SAMEORIGIN", res.getHeader("X-Frame-Options"));
        assertEquals("strict-origin-when-cross-origin", res.getHeader("Referrer-Policy"));
        assertEquals("camera=(self), microphone=(), geolocation=()", res.getHeader("Permissions-Policy"));

        ShopCatalogService mockCatalog = Mockito.mock(ShopCatalogService.class);
        ProductInfo p = new ProductInfo();
        p.setId(7);
        p.setName("iPhone 16 Pro Max");
        inventory.model.ShopProductView v = new inventory.model.ShopProductView(p, "iPhone", 1, new BigDecimal("34990000"), 5, 12, 5.0, 1);
        when(mockCatalog.browseProducts("", null, "default")).thenReturn(List.of(v));

        inventory.controller.SystemPublicController pubCtrl = new inventory.controller.SystemPublicController(mockCatalog);
        var health = pubCtrl.healthCheck();
        assertEquals(200, health.getStatusCodeValue());
        assertEquals("UP", health.getBody().get("status"));

        String robots = pubCtrl.robotsTxt(req);
        assertTrue(robots.contains("Sitemap: https://shop.example.com/sitemap.xml"));
        assertTrue(robots.contains("Disallow: /dashboard"));

        String sitemap = pubCtrl.sitemapXml(req);
        assertTrue(sitemap.contains("https://shop.example.com/shop/product/7"));
        assertTrue(sitemap.contains("https://shop.example.com/shop/warranty"));
    }

    @Test
    void lowStockBelowTenFlameAndVariantSelectionEndToEndWork() {
        ProductInfo p = new ProductInfo();
        p.setId(55);
        p.setCode("IP16PM-256-DT");
        p.setName("iPhone 16 Pro Max 256GB Titan Sa Mạc");
        p.setImgUrl("/assets/img/products/iphone-16-pro-max.jpg");

        inventory.model.ShopProductView ampleStock = new inventory.model.ShopProductView(p, "iPhone", 1, new BigDecimal("37170000"), 15, 12, 5.0, 2);
        assertFalse(ampleStock.isLowStock());
        assertFalse(ampleStock.isShowCardStockBadge());

        inventory.model.ShopProductView lowStock = new inventory.model.ShopProductView(p, "iPhone", 1, new BigDecimal("37170000"), 6, 12, 5.0, 2);
        assertTrue(lowStock.isLowStock());
        assertTrue(lowStock.isShowCardStockBadge());
        assertEquals("LOW_STOCK", lowStock.getStockStatusCode());

        inventory.model.ShopProductView outStock = new inventory.model.ShopProductView(p, "iPhone", 1, new BigDecimal("37170000"), 0, 12, 5.0, 2);
        assertFalse(outStock.isLowStock());
        assertTrue(outStock.isShowCardStockBadge());
        assertEquals("OUT_OF_STOCK", outStock.getStockStatusCode());

        assertEquals(3, lowStock.getStorageOptions().size());
        assertEquals(4, lowStock.getColorOptions().size());

        ShopCatalogService mockCatalog = Mockito.mock(ShopCatalogService.class);
        VoucherService mockVoucher = Mockito.mock(VoucherService.class);
        when(mockCatalog.getProductView(55)).thenReturn(lowStock);

        inventory.controller.CartController cartCtrl = new inventory.controller.CartController(mockCatalog, mockVoucher);
        MockHttpSession session = new MockHttpSession();
        java.util.Map<String, Object> req = new java.util.LinkedHashMap<>();
        req.put("productId", 55);
        req.put("qty", 1);
        req.put("selectedStorage", "512GB");
        req.put("selectedColor", "Titan Tự Nhiên");

        var addResp = cartCtrl.apiAddToCart(req, session);
        assertEquals(200, addResp.getStatusCodeValue());
        assertTrue(addResp.getBody().isSuccess());

        List<ShopCartItem> items = cartCtrl.refreshCartItems(session);
        assertEquals(1, items.size());
        assertEquals("512GB · Titan Tự Nhiên", items.get(0).getVariantLabel());
        assertEquals(new BigDecimal("40970000"), items.get(0).getUnitPrice());
        assertEquals("/assets/img/products/iphone-16-pro-1.jpg", items.get(0).getImgUrl());
    }

    @Test
    @SuppressWarnings("unchecked")
    void flashSaleConfigureBuyDecrementAndSoldOutFlowWorks() {
        inventory.dao.productInfoDA0 mockProductDao = Mockito.mock(inventory.dao.productInfoDA0.class);
        ShopCatalogService mockCatalog = Mockito.mock(ShopCatalogService.class);
        VoucherService mockVoucher = Mockito.mock(VoucherService.class);

        ProductInfo p = new ProductInfo();
        p.setId(88);
        p.setCode("IP16P-128-NT");
        p.setName("iPhone 16 Pro 128GB Titan Tự Nhiên");
        p.setImgUrl("/assets/img/products/iphone-16-pro.jpg");
        p.setSellPrice(new BigDecimal("30920000"));
        p.setActiveFlag(1);

        inventory.model.ShopProductView view = new inventory.model.ShopProductView(
                p, "iPhone", 1, new BigDecimal("30920000"), 10, 12, 5.0, 2);

        when(mockProductDao.findById(ProductInfo.class, 88)).thenReturn(p);
        when(mockCatalog.getProductView(88)).thenReturn(view);

        inventory.service.FlashSaleService fsService = new inventory.service.FlashSaleService(mockProductDao, mockCatalog);
        fsService.configureFlashSale(88, new BigDecimal("28990000"), 2, true);
        assertTrue(p.isFlashSaleEnabled());
        assertEquals(2, p.getFlashSaleRemaining());
        assertFalse(p.isFlashSaleSoldOut());

        inventory.controller.CartController cartCtrl = new inventory.controller.CartController(mockCatalog, mockVoucher, fsService);
        MockHttpSession session = new MockHttpSession();
        java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("productId", 88);
        body.put("qty", 1);

        // 1st buy -> remaining 1
        var r1 = cartCtrl.apiBuyFlashSale(body, session);
        assertEquals(200, r1.getStatusCodeValue());
        assertEquals(1, r1.getBody().getData().get("remaining"));
        assertEquals(Boolean.FALSE, r1.getBody().getData().get("soldOut"));

        // 2nd buy -> remaining 0 (sold out!)
        var r2 = cartCtrl.apiBuyFlashSale(body, session);
        assertEquals(200, r2.getStatusCodeValue());
        assertEquals(0, r2.getBody().getData().get("remaining"));
        assertEquals(Boolean.TRUE, r2.getBody().getData().get("soldOut"));
        assertTrue(r2.getBody().getMessage().contains("đã bán hết"));

        // 3rd buy -> rejected because sold out
        var r3 = cartCtrl.apiBuyFlashSale(body, session);
        assertEquals(400, r3.getStatusCodeValue());
        assertFalse(r3.getBody().isSuccess());
        assertTrue(r3.getBody().getMessage().contains("đã bán hết"));

        // Admin reset sold -> remaining back to 2
        fsService.resetFlashSaleSold(88);
        assertEquals(2, p.getFlashSaleRemaining());
        assertFalse(p.isFlashSaleSoldOut());
    }

    @Test
    void voucherBannerGeneratorRendersValidHighResPngForAllThemes() throws Exception {
        inventory.service.VoucherBannerGeneratorService gen = new inventory.service.VoucherBannerGeneratorService();
        String[] themes = {"APPLE_BLUE", "CHRISTMAS_RED", "MIDNIGHT_GOLD", "EMERALD_TECH", "TITANIUM_DARK"};
        for (String theme : themes) {
            Voucher v = new Voucher();
            v.setId(9);
            v.setCode("NOEL2026");
            v.setName("Giáng Sinh An Lành: Giảm ngay 800.000₫ cho thiết bị Apple VN/A");
            v.setDiscountType(Voucher.TYPE_FIXED);
            v.setDiscountValue(new BigDecimal("800000"));
            v.setMinOrderAmount(new BigDecimal("10000000"));
            v.setUsageLimit(50);
            v.setUsedCount(5);
            v.setEndDate(LocalDate.now().plusDays(20));
            v.setBannerTheme(theme);

            byte[] png = gen.renderVoucherBannerPng(v);
            assertNotNull(png);
            assertTrue(png.length > 5000, "PNG should be non-trivial for theme " + theme);
            // Verify PNG signature 89 50 4E 47
            assertEquals((byte) 0x89, png[0]);
            assertEquals((byte) 0x50, png[1]);
            assertEquals((byte) 0x4E, png[2]);
            assertEquals((byte) 0x47, png[3]);

            java.awt.image.BufferedImage decoded = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
            assertEquals(900, decoded.getWidth());
            assertEquals(320, decoded.getHeight());
        }

        inventory.controller.VoucherController vc = new inventory.controller.VoucherController(
                Mockito.mock(VoucherService.class), gen);
        var resp = vc.previewVoucherBannerPng("APPLE10", "Giảm 10% Apple VN/A", "PERCENT", "10", "2000000", "5000000", 200, "2026-12-31", "APPLE_BLUE");
        assertEquals(200, resp.getStatusCodeValue());
        assertNotNull(resp.getBody());
        assertTrue(resp.getBody().length > 5000);
    }

    @Test
    @SuppressWarnings("unchecked")
    void flashSaleHoldExpiresAfterFifteenMinutesAndReleasesSlot() {
        assertEquals(15, inventory.service.FlashSaleService.HOLD_DURATION_MINUTES);
        assertEquals(15L * 60L * 1000L, inventory.service.FlashSaleService.HOLD_DURATION_MS);

        inventory.dao.productInfoDA0 mockProductDao = Mockito.mock(inventory.dao.productInfoDA0.class);
        ShopCatalogService mockCatalog = Mockito.mock(ShopCatalogService.class);
        VoucherService mockVoucher = Mockito.mock(VoucherService.class);

        ProductInfo p = new ProductInfo();
        p.setId(99);
        p.setCode("IP16PM-256-FS");
        p.setName("iPhone 16 Pro Max 256GB Flash");
        p.setImgUrl("/assets/img/products/iphone-16-pro-max.jpg");
        p.setSellPrice(new BigDecimal("37170000"));
        p.setActiveFlag(1);

        inventory.model.ShopProductView view = new inventory.model.ShopProductView(
                p, "iPhone", 1, new BigDecimal("37170000"), 10, 12, 5.0, 2);
        when(mockProductDao.findById(ProductInfo.class, 99)).thenReturn(p);
        when(mockCatalog.getProductView(99)).thenReturn(view);

        inventory.service.FlashSaleService fsService = new inventory.service.FlashSaleService(mockProductDao, mockCatalog);
        fsService.configureFlashSale(99, new BigDecimal("34990000"), 1, true);

        inventory.controller.CartController cartCtrl = new inventory.controller.CartController(mockCatalog, mockVoucher, fsService);
        MockHttpSession session = new MockHttpSession();
        java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("productId", 99);
        body.put("qty", 1);

        // Claim the only slot -> remaining = 0, held for 15 minutes
        var claimResp = cartCtrl.apiBuyFlashSale(body, session);
        assertEquals(200, claimResp.getStatusCodeValue());
        assertEquals(0, p.getFlashSaleRemaining());
        assertEquals(15, claimResp.getBody().getData().get("holdMinutes"));
        long expiresAt = ((Number) claimResp.getBody().getData().get("holdExpiresAt")).longValue();
        String token = String.valueOf(claimResp.getBody().getData().get("holdToken"));
        assertTrue(fsService.isHoldValid(token));

        // 14 minutes later -> still held, not expired
        assertEquals(0, fsService.releaseExpiredHoldsAt(expiresAt - 60_000L));
        assertEquals(0, p.getFlashSaleRemaining());

        // Past 15 minutes -> automatically released back to remaining = 1
        assertEquals(1, fsService.releaseExpiredHoldsAt(expiresAt + 1_000L));
        assertEquals(1, p.getFlashSaleRemaining());
        assertFalse(fsService.isHoldValid(token));

        // Cart refresh notices hold expired and restores regular price
        List<ShopCartItem> refreshed = cartCtrl.refreshCartItems(session);
        assertEquals(1, refreshed.size());
        assertFalse(refreshed.get(0).isFlashHoldActive());
        assertEquals(new BigDecimal("37170000"), refreshed.get(0).getUnitPrice());

        // Claim again, then remove from cart before 15m -> immediately releases slot
        var claim2 = cartCtrl.apiBuyFlashSale(body, session);
        assertEquals(200, claim2.getStatusCodeValue());
        assertEquals(0, p.getFlashSaleRemaining());
        cartCtrl.removeForm(99, session);
        assertEquals(1, p.getFlashSaleRemaining());

        // Claim a 3rd time, then confirm on checkout -> never expires even after +20m
        var claim3 = cartCtrl.apiBuyFlashSale(body, session);
        String token3 = String.valueOf(claim3.getBody().getData().get("holdToken"));
        long exp3 = ((Number) claim3.getBody().getData().get("holdExpiresAt")).longValue();
        fsService.confirmHold(token3);
        assertEquals(0, fsService.releaseExpiredHoldsAt(exp3 + 300_000L));
        assertEquals(0, p.getFlashSaleRemaining());
    }

    @Test
    @SuppressWarnings("unchecked")
    void quickViewJsonExposesFlashSaleMetadataAndClaimPreservesSelectedColor() {
        inventory.dao.productInfoDA0 mockProductDao = Mockito.mock(inventory.dao.productInfoDA0.class);
        ShopCatalogService mockCatalog = Mockito.mock(ShopCatalogService.class);
        VoucherService mockVoucher = Mockito.mock(VoucherService.class);
        ReviewService mockReview = Mockito.mock(ReviewService.class);

        ProductInfo p = new ProductInfo();
        p.setId(105);
        p.setCode("IP16PM-256-V20");
        p.setName("iPhone 16 Pro Max 256GB Titan Sa Mạc");
        p.setImgUrl("/assets/img/products/iphone-16-pro-max.jpg");
        p.setSellPrice(new BigDecimal("37170000"));
        p.setActiveFlag(1);

        inventory.model.ShopProductView view = new inventory.model.ShopProductView(
                p, "iPhone", 1, new BigDecimal("37170000"), 8, 12, 5.0, 3);
        when(mockProductDao.findById(ProductInfo.class, 105)).thenReturn(p);
        when(mockCatalog.getProductView(105)).thenReturn(view);

        inventory.service.FlashSaleService fsService = new inventory.service.FlashSaleService(mockProductDao, mockCatalog);
        fsService.configureFlashSale(105, new BigDecimal("34900000"), 4, true);

        inventory.controller.ShopController shopCtrl = new inventory.controller.ShopController(
                mockCatalog, mockVoucher, mockReview, fsService);
        var qvResp = shopCtrl.apiProductQuickView(105);
        assertEquals(200, qvResp.getStatusCodeValue());
        java.util.Map<String, Object> qvData = qvResp.getBody().getData();
        assertEquals(Boolean.TRUE, qvData.get("flashSaleEnabled"));
        assertEquals(Boolean.TRUE, qvData.get("hasFlashDiscount"));
        assertEquals(new BigDecimal("34900000"), qvData.get("flashSaleDisplayPrice"));
        assertEquals(4, qvData.get("flashSaleRemaining"));
        assertEquals(Boolean.FALSE, qvData.get("flashSaleSoldOut"));

        inventory.controller.CartController cartCtrl = new inventory.controller.CartController(mockCatalog, mockVoucher, fsService);
        MockHttpSession session = new MockHttpSession();
        java.util.Map<String, Object> req = new java.util.LinkedHashMap<>();
        req.put("productId", 105);
        req.put("qty", 1);
        req.put("selectedColor", "Titan Tự Nhiên");
        var claimResp = cartCtrl.apiBuyFlashSale(req, session);
        assertEquals(200, claimResp.getStatusCodeValue());

        List<ShopCartItem> items = cartCtrl.refreshCartItems(session);
        assertEquals(1, items.size());
        assertEquals("Titan Tự Nhiên", items.get(0).getSelectedColor());
        assertEquals(new BigDecimal("34900000"), items.get(0).getUnitPrice());
        assertTrue(items.get(0).isFlashHoldActive());
    }

    @Test
    @SuppressWarnings("unchecked")
    void shopAiAdvisorReportsFlashSaleDealsAndCartComputesFlashSavings() {
        ShopCatalogService mockCatalog = Mockito.mock(ShopCatalogService.class);
        VoucherService mockVoucher = Mockito.mock(VoucherService.class);
        inventory.dao.productInfoDA0 mockProductDao = Mockito.mock(inventory.dao.productInfoDA0.class);

        ProductInfo p = new ProductInfo();
        p.setId(201);
        p.setCode("IP16PM-AI");
        p.setName("iPhone 16 Pro Max 256GB Titan Sa Mạc");
        p.setSellPrice(new BigDecimal("37170000"));
        p.setFlashSaleActive(1);
        p.setFlashSalePrice(new BigDecimal("34940000"));
        p.setFlashSaleQty(5);
        p.setFlashSaleSold(2);
        p.setActiveFlag(1);

        inventory.model.ShopProductView view = new inventory.model.ShopProductView(
                p, "iPhone", 1, new BigDecimal("37170000"), 10, 12, 5.0, 2);
        Voucher v = new Voucher();
        v.setCode("NOEL2026");
        v.setName("Giáng Sinh An Lành giảm 800K");
        v.setMinOrderAmount(new BigDecimal("10000000"));

        when(mockCatalog.browseProducts("", null, "default")).thenReturn(List.of(view));
        when(mockCatalog.getProductView(201)).thenReturn(view);
        when(mockProductDao.findById(ProductInfo.class, 201)).thenReturn(p);
        when(mockVoucher.findActivePublicVouchers()).thenReturn(List.of(v));

        ShopAiService ai = new ShopAiService(new com.fasterxml.jackson.databind.ObjectMapper(), mockCatalog, mockVoucher);
        String flashReply = ai.askShoppingAdvisor("Hiện có Flash Sale Giờ Vàng nào và giữ suất bao lâu?");
        assertTrue(flashReply.contains("iPhone 16 Pro Max"), "AI should mention live Flash Sale product");
        assertTrue(flashReply.contains("15 phút"), "AI should explain 15-minute hold policy");
        assertTrue(flashReply.contains("3/5"), "AI should report live remaining slots");

        String voucherReply = ai.askShoppingAdvisor("Có mã voucher giảm giá nào không?");
        assertTrue(voucherReply.contains("**NOEL2026**"), "AI should wrap voucher code for clickable pill");

        inventory.service.FlashSaleService fsService = new inventory.service.FlashSaleService(mockProductDao, mockCatalog);
        inventory.controller.CartController cartCtrl = new inventory.controller.CartController(mockCatalog, mockVoucher, fsService);
        MockHttpSession session = new MockHttpSession();
        java.util.Map<String, Object> req = new java.util.LinkedHashMap<>();
        req.put("productId", 201);
        req.put("qty", 1);
        var resp = cartCtrl.apiBuyFlashSale(req, session);
        assertEquals(200, resp.getStatusCodeValue());
        List<ShopCartItem> refreshed = cartCtrl.refreshCartItems(session);
        assertEquals(new BigDecimal("2230000"), cartCtrl.computeFlashSavings(refreshed));
    }

    @Test
    @SuppressWarnings("unchecked")
    void flashSaleLiveStatusApiAndCartClearReleaseActiveHoldsCleanly() {
        inventory.dao.productInfoDA0 mockProductDao = Mockito.mock(inventory.dao.productInfoDA0.class);
        ShopCatalogService mockCatalog = Mockito.mock(ShopCatalogService.class);
        VoucherService mockVoucher = Mockito.mock(VoucherService.class);

        ProductInfo p = new ProductInfo();
        p.setId(301);
        p.setCode("IP16-CLEAR");
        p.setName("iPhone 16 Pro 256GB");
        p.setSellPrice(new BigDecimal("30000000"));
        p.setActiveFlag(1);

        inventory.model.ShopProductView view = new inventory.model.ShopProductView(
                p, "iPhone", 1, new BigDecimal("30000000"), 10, 12, 5.0, 1);
        when(mockProductDao.findById(ProductInfo.class, 301)).thenReturn(p);
        when(mockCatalog.getProductView(301)).thenReturn(view);
        when(mockCatalog.browseProducts("", null, "default", "", false)).thenReturn(List.of(view));

        inventory.service.FlashSaleService fsService = new inventory.service.FlashSaleService(mockProductDao, mockCatalog);
        fsService.configureFlashSale(301, new BigDecimal("27990000"), 2, true);

        inventory.controller.CartController cartCtrl = new inventory.controller.CartController(mockCatalog, mockVoucher, fsService);
        MockHttpSession session = new MockHttpSession();
        java.util.Map<String, Object> req = new java.util.LinkedHashMap<>();
        req.put("productId", 301);
        req.put("qty", 1);
        assertEquals(200, cartCtrl.apiBuyFlashSale(req, session).getStatusCodeValue());
        assertEquals(1, p.getFlashSaleRemaining());

        // Live status endpoint reflects decremented slot
        var statusResp = cartCtrl.apiFlashSaleStatus();
        assertEquals(200, statusResp.getStatusCodeValue());
        assertEquals(1, statusResp.getBody().getData().size());
        assertEquals(1, statusResp.getBody().getData().get(0).get("remaining"));

        // Clear all cart releases the active 15m Flash Sale hold back to 2
        var clearResp = cartCtrl.apiClearCart(session);
        assertEquals(200, clearResp.getStatusCodeValue());
        assertEquals(2, p.getFlashSaleRemaining());
        assertEquals(0, cartCtrl.refreshCartItems(session).size());
    }

    @Test
    void voucherResolvedBannerUrlIncludesCacheBusterAndHomeSweepReleasesExpiredHolds() {
        Voucher v = new Voucher();
        v.setId(42);
        v.setCode("NOEL2026");
        v.setBannerUrl("/api/shop/voucher/banner/42.png");
        v.setUpdateDate(java.time.Instant.ofEpochSecond(1765000000L));
        assertEquals("/api/shop/voucher/banner/42.png?v=1765000000", v.getResolvedBannerUrl());

        inventory.service.FlashSaleService mockFs = Mockito.mock(inventory.service.FlashSaleService.class);
        when(mockFs.releaseExpiredHoldsAt(Mockito.anyLong())).thenReturn(2);
        inventory.controller.HomeController homeCtrl = new inventory.controller.HomeController(
                Mockito.mock(inventory.service.DashboardService.class),
                Mockito.mock(OrderService.class),
                Mockito.mock(inventory.service.ServiceTicketService.class),
                Mockito.mock(VoucherService.class),
                mockFs,
                new com.fasterxml.jackson.databind.ObjectMapper()
        );
        MockHttpSession session = new MockHttpSession();
        String viewName = homeCtrl.releaseExpiredFlashHolds(session);
        assertEquals("redirect:/dashboard#flashSaleControl", viewName);
        String msg = String.valueOf(session.getAttribute(inventory.utils.constant.MSG_SUCCESS));
        assertTrue(msg.contains("2 suất Flash Sale"), "Success flash message should report 2 released slots");
    }

    @Test
    @SuppressWarnings("unchecked")
    void flashSaleCartQtyIncreaseClaimsQuotaAndDecreaseReleasesSlot() {
        inventory.dao.productInfoDA0 mockProductDao = Mockito.mock(inventory.dao.productInfoDA0.class);
        ShopCatalogService mockCatalog = Mockito.mock(ShopCatalogService.class);
        VoucherService mockVoucher = Mockito.mock(VoucherService.class);

        ProductInfo p = new ProductInfo();
        p.setId(401);
        p.setCode("IP16-QTY");
        p.setName("iPhone 16 Pro Max Flash Qty");
        p.setSellPrice(new BigDecimal("37000000"));
        p.setActiveFlag(1);

        inventory.model.ShopProductView view = new inventory.model.ShopProductView(
                p, "iPhone", 1, new BigDecimal("37000000"), 10, 12, 5.0, 2);
        when(mockProductDao.findById(ProductInfo.class, 401)).thenReturn(p);
        when(mockCatalog.getProductView(401)).thenReturn(view);

        inventory.service.FlashSaleService fsService = new inventory.service.FlashSaleService(mockProductDao, mockCatalog);
        fsService.configureFlashSale(401, new BigDecimal("34000000"), 2, true);

        inventory.controller.CartController cartCtrl = new inventory.controller.CartController(mockCatalog, mockVoucher, fsService);
        MockHttpSession session = new MockHttpSession();
        java.util.Map<String, Object> buyBody = new java.util.LinkedHashMap<>();
        buyBody.put("productId", 401);
        buyBody.put("qty", 1);
        assertEquals(200, cartCtrl.apiBuyFlashSale(buyBody, session).getStatusCodeValue());
        assertEquals(1, p.getFlashSaleRemaining());

        // Increasing qty from 1 -> 2 claims the 2nd Flash Sale slot -> remaining = 0
        java.util.Map<String, Object> up2 = new java.util.LinkedHashMap<>();
        up2.put("productId", 401);
        up2.put("qty", 2);
        assertEquals(200, cartCtrl.apiUpdateCart(up2, session).getStatusCodeValue());
        assertEquals(0, p.getFlashSaleRemaining());

        // Increasing qty from 2 -> 3 must fail because Flash Sale quota is sold out
        java.util.Map<String, Object> up3 = new java.util.LinkedHashMap<>();
        up3.put("productId", 401);
        up3.put("qty", 3);
        assertEquals(400, cartCtrl.apiUpdateCart(up3, session).getStatusCodeValue());
        assertEquals(0, p.getFlashSaleRemaining());

        // Decreasing qty from 2 -> 1 immediately releases 1 slot back to remaining = 1
        java.util.Map<String, Object> down1 = new java.util.LinkedHashMap<>();
        down1.put("productId", 401);
        down1.put("qty", 1);
        assertEquals(200, cartCtrl.apiUpdateCart(down1, session).getStatusCodeValue());
        assertEquals(1, p.getFlashSaleRemaining());
    }

    @Test
    void voucherServiceStripsSpacesAndRejectsInvalidRanges() {
        inventory.dao.VoucherDAO mockDao = Mockito.mock(inventory.dao.VoucherDAO.class);
        when(mockDao.findByCodeIgnoreCase(Mockito.anyString())).thenReturn(List.of());
        VoucherService vs = new VoucherService(mockDao);

        Voucher badDate = new Voucher();
        badDate.setCode("TEST 2026");
        badDate.setName("Test");
        badDate.setDiscountType(Voucher.TYPE_FIXED);
        badDate.setDiscountValue(new BigDecimal("100000"));
        badDate.setStartDate(java.time.LocalDate.of(2026, 12, 20));
        badDate.setEndDate(java.time.LocalDate.of(2026, 12, 10));
        assertThrows(IllegalArgumentException.class, () -> vs.saveOrUpdate(badDate));

        Voucher valid = new Voucher();
        valid.setCode("  noel  2026  ");
        valid.setName("Giáng Sinh 2026");
        valid.setDiscountType(Voucher.TYPE_FIXED);
        valid.setDiscountValue(new BigDecimal("500000"));
        valid.setStartDate(java.time.LocalDate.of(2026, 12, 1));
        valid.setEndDate(java.time.LocalDate.of(2026, 12, 31));
        vs.saveOrUpdate(valid);
        assertEquals("NOEL2026", valid.getCode());
    }

    @Test
    void warrantyItemRecordCalculatesRemainingPercentAccurately() {
        java.time.LocalDate start = java.time.LocalDate.of(2026, 1, 1);
        java.time.LocalDate expiry = java.time.LocalDate.of(2027, 1, 1);

        ServiceTicketService.WarrantyItemRecord full = new ServiceTicketService.WarrantyItemRecord(
                10, "IP16PM", "iPhone 16 Pro Max", 1, 12, start, expiry, 365, true);
        assertEquals(100, full.getRemainingPercent());

        ServiceTicketService.WarrantyItemRecord half = new ServiceTicketService.WarrantyItemRecord(
                10, "IP16PM", "iPhone 16 Pro Max", 1, 12, start, expiry, 183, true);
        assertEquals(50, half.getRemainingPercent());

        ServiceTicketService.WarrantyItemRecord nearlyDone = new ServiceTicketService.WarrantyItemRecord(
                10, "IP16PM", "iPhone 16 Pro Max", 1, 12, start, expiry, 2, true);
        assertEquals(4, nearlyDone.getRemainingPercent());

        ServiceTicketService.WarrantyItemRecord expired = new ServiceTicketService.WarrantyItemRecord(
                10, "IP16PM", "iPhone 16 Pro Max", 1, 12, start, expiry, 0, false);
        assertEquals(0, expired.getRemainingPercent());
    }

    @Test
    void userCartPersistsAcrossLogoutAndReLoginAndMergesGuestCart() {
        ShopCatalogService catalogService = mock(ShopCatalogService.class);
        VoucherService voucherService = mock(VoucherService.class);
        productInfoDA0 productDAO = mock(productInfoDA0.class);
        UserCartItemDAO userCartItemDAO = mock(UserCartItemDAO.class);

        List<UserCartItem> inMemoryDb = new ArrayList<>();
        when(userCartItemDAO.findByUserId(42)).thenAnswer(inv -> new ArrayList<>(inMemoryDb));
        doAnswer(inv -> { inMemoryDb.clear(); return null; }).when(userCartItemDAO).deleteByUserId(42);
        doAnswer(inv -> { inMemoryDb.add(inv.getArgument(0)); return null; }).when(userCartItemDAO).save(any(UserCartItem.class));

        ProductInfo p1 = new ProductInfo();
        p1.setId(101);
        p1.setCode("IP16PM-256-DT");
        p1.setName("iPhone 16 Pro Max 256GB Titan Sa Mạc");
        p1.setImgUrl("/assets/img/products/iphone-16-pro-max-1.jpg");
        p1.setSellPrice(new BigDecimal("32990000"));
        p1.setWarrantyMonths(12);
        p1.setActiveFlag(1);
        p1.setFlashSaleActive(1);
        p1.setFlashSalePrice(new BigDecimal("30990000"));
        p1.setFlashSaleQty(3);
        p1.setFlashSaleSold(0);

        ProductInfo p2 = new ProductInfo();
        p2.setId(202);
        p2.setCode("CHG-20W-USBC");
        p2.setName("Củ sạc nhanh Apple USB-C 20W");
        p2.setImgUrl("/assets/img/products/apple-charger-20w-1.jpg");
        p2.setSellPrice(new BigDecimal("490000"));
        p2.setWarrantyMonths(6);
        p2.setActiveFlag(1);

        when(productDAO.findById(ProductInfo.class, 101)).thenReturn(p1);
        when(catalogService.getProductView(101)).thenAnswer(inv -> new ShopProductView(p1, "iPhone", 1, p1.getSellPrice(), 10, 12, 5.0, 2));
        when(catalogService.getProductView(202)).thenAnswer(inv -> new ShopProductView(p2, "Phụ kiện", 4, p2.getSellPrice(), 20, 6, 5.0, 1));

        FlashSaleService flashSaleService = new FlashSaleService(productDAO, catalogService);
        UserCartService userCartService = new UserCartService(userCartItemDAO);
        CartController cartController = new CartController(catalogService, voucherService, flashSaleService, userCartService);

        User customer = new User();
        customer.setId(42);
        customer.setUserName("customer");

        // 1. Logged-in session adds Flash Sale item + applies voucher
        org.springframework.mock.web.MockHttpSession session1 = new org.springframework.mock.web.MockHttpSession();
        session1.setAttribute(constant.userInf, customer);
        cartController.apiBuyFlashSale(Map.of("productId", 101, "qty", 1), session1);
        session1.setAttribute(constant.APPLIED_VOUCHER_SESSION, "WELCOME500K");
        assertEquals(1, p1.getEffectiveFlashSaleSold());

        // 2. Logout saves cart to DB AND releases temporary 15m Flash Sale hold
        cartController.saveAndReleaseHoldsOnLogout(session1);
        session1.invalidate();
        assertEquals(1, inMemoryDb.size());
        assertEquals("WELCOME500K", inMemoryDb.get(0).getAppliedVoucherCode());
        assertEquals(0, p1.getEffectiveFlashSaleSold());

        // 3. Re-login with a brand-new session + a guest item (p2) -> merges cleanly!
        Map<Integer, ShopCartItem> guestCart = new LinkedHashMap<>();
        guestCart.put(202, new ShopCartItem(202, p2.getCode(), p2.getName(), p2.getImgUrl(), p2.getSellPrice(), 1, 20, 6));
        org.springframework.mock.web.MockHttpSession session2 = new org.springframework.mock.web.MockHttpSession();
        session2.setAttribute(constant.userInf, customer);
        cartController.hydrateUserCartOnLogin(session2, customer, guestCart, null);

        List<ShopCartItem> restored = cartController.refreshCartItems(session2);
        assertEquals(2, restored.size());
        assertEquals("WELCOME500K", cartController.getSessionVoucherCode(session2));

        // 4. Clearing after placing order wipes both session and DB
        cartController.clearUserCartAfterOrder(session2, 42);
        assertTrue(inMemoryDb.isEmpty());
        assertTrue(cartController.refreshCartItems(session2).isEmpty());
    }

    @Test
    void memberLoyaltyTierDiscountAndPointsRedemptionWorkEndToEnd() {
        SalesOrderDAO mockOrderDao = mock(SalesOrderDAO.class);
        MemberLoyaltyService loyaltyService = new MemberLoyaltyService(mockOrderDao);

        SalesOrder completed1 = new SalesOrder();
        completed1.setStatus(constant.ORDER_COMPLETED);
        completed1.setPaymentStatus(constant.PAY_PAID);
        completed1.setTotalAmount(new BigDecimal("45000000")); // 45Tr -> Gold (2%), 450 points
        completed1.setPointsRedeemed(50); // 400 available points = 400,000 VND

        SalesOrder shippingPaid = new SalesOrder();
        shippingPaid.setStatus(constant.ORDER_SHIPPING);
        shippingPaid.setPaymentStatus(constant.PAY_PAID);
        shippingPaid.setTotalAmount(new BigDecimal("25000000")); // Not completed yet -> pending points ONLY!

        SalesOrder cancelled = new SalesOrder();
        cancelled.setStatus(constant.ORDER_CANCELLED);
        cancelled.setTotalAmount(new BigDecimal("50000000"));
        cancelled.setPointsRedeemed(200); // Ignored because cancelled -> refunded!

        when(mockOrderDao.findByProperty("customer.id", 77)).thenReturn(List.of(completed1, shippingPaid, cancelled));

        MemberLoyaltyService.MemberLoyaltyProfile profile = loyaltyService.getProfile(77);
        assertEquals("gold", profile.getTierKey());
        assertEquals(2, profile.getDiscountPercent());
        assertEquals(1, profile.getQualifyingOrders(), "Only COMPLETED orders qualify for VIP tier");
        assertEquals(450, profile.getEarnedPoints());
        assertEquals(250, profile.getPendingPoints(), "In-progress shipping order points remain pending until COMPLETED");
        assertEquals(400, profile.getAvailablePoints());
        assertEquals(0, new BigDecimal("400000").compareTo(profile.getAvailablePointsValue()));

        // Verify duplicate variant prevention + 3M installment eligibility + iPhone 8 Like New
        ShopCartItem dupSample = new ShopCartItem(10, "IP16-128-UL", "iPhone 16 128GB Xanh Lưu Ly", "", new BigDecimal("21490000"), 1, 5, 12);
        dupSample.setSelectedStorage("128GB");
        dupSample.setSelectedColor("Xanh Lưu Ly");
        assertEquals("iPhone 16 128GB Xanh Lưu Ly", OrderService.buildCleanVariantDisplayName("iPhone 16 128GB Xanh Lưu Ly", dupSample));

        dupSample.setSelectedStorage("256GB");
        assertEquals("iPhone 16 128GB Xanh Lưu Ly (256GB)", OrderService.buildCleanVariantDisplayName("iPhone 16 128GB Xanh Lưu Ly", dupSample));

        ProductInfo charger = new ProductInfo();
        charger.setId(90);
        charger.setCode("CHG-20W");
        charger.setName("Củ sạc nhanh Apple USB-C 20W");
        charger.setSellPrice(new BigDecimal("490000"));
        ShopProductView chargerView = new ShopProductView(charger, "Phụ kiện", 4, charger.getSellPrice(), 10, 6, 0.0, 0);
        assertFalse(chargerView.isInstallmentEligible(), "Items under 3M VND must not offer 0% installment");

        BigDecimal tierDiscount = loyaltyService.calculateTierDiscount(profile, new BigDecimal("30000000"));
        assertEquals(0, new BigDecimal("600000").compareTo(tierDiscount));

        MemberLoyaltyService.PointsRedemptionPreview preview =
                loyaltyService.calculatePointsRedemption(profile, new BigDecimal("30000000"), new BigDecimal("29400000"));
        assertEquals(400, preview.getPointsUsed());
        assertEquals(0, new BigDecimal("400000").compareTo(preview.getDiscountAmount()));
    }

    @Test
    void verifiedReviewsHelpfulVoteAndQuickSpecsWorkAccurately() {
        ProductInfo p = new ProductInfo();
        p.setId(501);
        p.setCode("IP16PM-256-DT");
        p.setName("iPhone 16 Pro Max 256GB Titan Sa Mạc");
        p.setSellPrice(new BigDecimal("32990000"));
        ShopProductView view = new ShopProductView(p, "iPhone", 1, p.getSellPrice(), 5, 12, 5.0, 1);
        assertEquals(3, view.getQuickSpecs().size());
        assertTrue(view.getQuickSpecs().get(0).contains("6.9"));

        inventory.dao.ProductReviewDAO reviewDao = mock(inventory.dao.ProductReviewDAO.class);
        productInfoDA0 productDao = mock(productInfoDA0.class);
        UserDAO userDao = mock(UserDAO.class);
        SalesOrderDAO orderDao = mock(SalesOrderDAO.class);

        User buyer = new User();
        buyer.setId(99);
        buyer.setName("Nguyễn Văn A");

        inventory.dao.entity.ProductReview r = new inventory.dao.entity.ProductReview();
        r.setId(12);
        r.setUser(buyer);
        r.setProduct(p);
        r.setRating(5);
        r.setComment("Máy nguyên seal đẹp xuất sắc!");
        r.setVerifiedPurchase(Boolean.FALSE);
        r.setHelpfulCount(2);
        r.setActiveFlag(1);

        when(orderDao.hasCustomerPurchasedProduct(99, 501)).thenReturn(true);
        when(reviewDao.findById(inventory.dao.entity.ProductReview.class, 12)).thenReturn(r);

        ReviewService rs = new ReviewService(reviewDao, productDao, userDao, orderDao);
        java.util.Set<Integer> verifiedIds = rs.resolveVerifiedReviewIds(501, List.of(r));
        assertTrue(verifiedIds.contains(12));

        int afterAdd = rs.voteHelpful(12, true);
        assertEquals(3, afterAdd);
        int afterRemove = rs.voteHelpful(12, false);
        assertEquals(2, afterRemove);
    }

    @Test
    void code128BarcodeEncoderAndSignedWarrantyQrSmartLookupWorkAccurately() {
        OrderDocumentService docService = new OrderDocumentService();
        OrderDocumentService.Code128Barcode barcode = OrderDocumentService.encodeCode128B("DH-20261211-9702");
        assertEquals("DH-20261211-9702", barcode.getEncodedText());
        // ISO/IEC 15417 Code 128B/C hybrid: 10 quiet + 15*11 + 13 Stop + 10 quiet = 198 modules (wider & crisper bars!)
        assertEquals(198, barcode.getTotalWidth());
        assertFalse(barcode.getBars().isEmpty());
        assertEquals(10, barcode.getBars().get(0)[0], "Left quiet zone must be 10 modules");
        assertEquals(2, barcode.getBars().get(0)[1], "Start Code B begins with 2-module bar");

        User owner = new User();
        owner.setId(55);
        owner.setName("Nguyễn Minh Quân");
        owner.setEmail("quan@gmail.com");

        ProductInfo prod = new ProductInfo();
        prod.setId(101);
        prod.setCode("IP16PM-256-DT");
        prod.setName("iPhone 16 Pro Max 256GB Titan Sa Mạc");

        SalesOrder order = new SalesOrder();
        order.setId(702);
        order.setOrderCode("DH-20261211-9702");
        order.setCustomer(owner);
        order.setReceiverName("Nguyễn Minh Quân");
        order.setReceiverPhone("0909123456");
        order.setStatus(constant.ORDER_SHIPPING);
        order.setPaymentStatus(constant.PAY_PAID);
        order.setTotalAmount(new BigDecimal("30990000"));
        order.setSubtotal(new BigDecimal("30990000"));
        order.setCreateDate(Instant.now());
        order.setApprovedAt(Instant.now());

        SalesOrderItem item = new SalesOrderItem();
        item.setProduct(prod);
        item.setProductCode(prod.getCode());
        item.setProductName(prod.getName());
        item.setQty(1);
        item.setWarrantyMonths(12);
        item.setUnitPrice(new BigDecimal("30990000"));
        item.setLineTotal(new BigDecimal("30990000"));
        order.addItem(item);

        OrderDocumentService.OrderDocumentView docView = docService.buildDocumentView(order);
        assertEquals(198, docView.getBarcodeTotalWidth());
        assertTrue(OrderDocumentService.isValidWarrantyToken(order, docView.getWarrantyToken()));
        assertFalse(OrderDocumentService.isValidWarrantyToken(order, "BADTOKEN00000000"));
        assertTrue(docView.getWarrantyLookupPath().contains("/w/DH-20261211-9702/" + docView.getWarrantyToken()));

        SalesOrderDAO orderDao = mock(SalesOrderDAO.class);
        when(orderDao.findByOrderCode("DH-20261211-9702")).thenReturn(order);
        ServiceTicketService svc = new ServiceTicketService(
                mock(inventory.dao.ServiceTicketDAO.class),
                orderDao,
                mock(productInfoDA0.class),
                mock(UserDAO.class)
        );

        // 1. Guest scanning signed QR token -> unlocked directly without phone
        ServiceTicketService.WarrantyLookupResult byQr =
                svc.lookupWarrantySmart("DH-20261211-9702", "", docView.getWarrantyToken(), null, false);
        assertTrue(byQr.isFound());
        assertEquals("QR_TOKEN", byQr.getAuthSource());
        assertEquals(1, byQr.getItems().size());

        // 2. Logged-in owner scanning plain Code 128 barcode -> unlocked directly
        ServiceTicketService.WarrantyLookupResult byOwner =
                svc.lookupWarrantySmart("DH-20261211-9702", "", "", 55, false);
        assertTrue(byOwner.isFound());
        assertEquals("OWNER", byOwner.getAuthSource());

        // 3. Internal staff scanning plain Code 128 barcode at desk -> unlocked directly
        ServiceTicketService.WarrantyLookupResult byStaff =
                svc.lookupWarrantySmart("DH-20261211-9702", "", "", 1, true);
        assertTrue(byStaff.isFound());
        assertEquals("STAFF", byStaff.getAuthSource());

        // 4. Unauthenticated guest scanning plain barcode without phone -> asks for phone for privacy
        ServiceTicketService.WarrantyLookupResult byGuest =
                svc.lookupWarrantySmart("DH-20261211-9702", "", "", null, false);
        assertFalse(byGuest.isFound());
        assertTrue(byGuest.isPhoneRequiredHint());
    }

    @Test
    void auditV51GuardsCodPaymentSingleUseWelcomeVoucherAndFlashSaleSchedule() {
        // 1. COD order cannot be marked PAID while still SHIPPING; allowed once COMPLETED
        SalesOrderDAO orderDao = mock(SalesOrderDAO.class);
        SalesOrder codOrder = new SalesOrder();
        codOrder.setId(901);
        codOrder.setOrderCode("DH-20261210-4757");
        codOrder.setPaymentMethod(constant.PAY_COD);
        codOrder.setPaymentStatus(constant.PAY_UNPAID);
        codOrder.setStatus(constant.ORDER_SHIPPING);
        when(orderDao.findById(SalesOrder.class, 901)).thenReturn(codOrder);

        OrderService orderSvc = new OrderService(
                orderDao,
                mock(productInfoDA0.class),
                mock(ProductinStockDAO.class),
                mock(UserDAO.class),
                mock(VoucherService.class),
                mock(InvoiceService.class),
                mock(ProductinStockService.class),
                mock(HistoryDAO.class)
        );
        assertThrows(IllegalStateException.class, () -> orderSvc.confirmPayment(901, "admin"),
                "COD orders in SHIPPING status must not be confirmed PAID");

        codOrder.setStatus(constant.ORDER_COMPLETED);
        SalesOrder paidCod = orderSvc.confirmPayment(901, "admin");
        assertEquals(constant.PAY_PAID, paidCod.getPaymentStatus());

        // 2. New-customer voucher WELCOME500K blocked on second use by same account or phone
        inventory.dao.VoucherDAO voucherDao = mock(inventory.dao.VoucherDAO.class);
        Voucher welcome = new Voucher();
        welcome.setId(11);
        welcome.setCode("WELCOME500K");
        welcome.setName("Chào khách mới giảm 500K");
        welcome.setDiscountType(Voucher.TYPE_FIXED);
        welcome.setDiscountValue(new BigDecimal("500000"));
        welcome.setMinOrderAmount(new BigDecimal("10000000"));
        welcome.setUsageLimit(100);
        welcome.setUsedCount(2);
        welcome.setActiveFlag(1);
        when(voucherDao.findByCodeIgnoreCase("WELCOME500K")).thenReturn(List.of(welcome));

        SalesOrderDAO voucherOrderDao = mock(SalesOrderDAO.class);
        when(voucherOrderDao.hasCustomerUsedVoucher(5, "0909123456", "WELCOME500K")).thenReturn(true);
        when(voucherOrderDao.hasCustomerUsedVoucher(99, "0988777666", "WELCOME500K")).thenReturn(false);

        VoucherService voucherSvc = new VoucherService(voucherDao);
        voucherSvc.setSalesOrderDAO(voucherOrderDao);
        assertTrue(voucherSvc.isSingleUseNewCustomerVoucher(welcome));

        VoucherService.VoucherValidationResult repeatRes =
                voucherSvc.validateForOrder("WELCOME500K", new BigDecimal("20000000"), 5, "0909123456");
        assertFalse(repeatRes.isValid(), "Returning customer must be blocked from reusing WELCOME500K");
        assertTrue(repeatRes.getMessage().contains("1 lần"));

        VoucherService.VoucherValidationResult firstRes =
                voucherSvc.validateForOrder("WELCOME500K", new BigDecimal("20000000"), 99, "0988777666");
        assertTrue(firstRes.isValid(), "New customer should be allowed to use WELCOME500K once");
        assertEquals(new BigDecimal("500000"), firstRes.getDiscountAmount());

        // 3. Flash Sale rejects 0%-discount price (flashPrice >= sellPrice) and enforces Start/End window
        productInfoDA0 prodDao = mock(productInfoDA0.class);
        ShopCatalogService catalogSvc = mock(ShopCatalogService.class);
        ProductInfo ipad = new ProductInfo();
        ipad.setId(501);
        ipad.setCode("IPAD-PRO-M4");
        ipad.setName("iPad Pro M4 11 inch Wi-Fi 256GB");
        ipad.setSellPrice(new BigDecimal("28490000"));
        ipad.setActiveFlag(1);
        inventory.model.ShopProductView ipadView = new inventory.model.ShopProductView(
                ipad, "iPad", 2, new BigDecimal("28490000"), 5, 12, 5.0, 1);
        when(prodDao.findById(ProductInfo.class, 501)).thenReturn(ipad);
        when(catalogSvc.getProductView(501)).thenReturn(ipadView);

        FlashSaleService fsSvc = new FlashSaleService(prodDao, catalogSvc);
        assertThrows(IllegalArgumentException.class,
                () -> fsSvc.configureFlashSale(501, new BigDecimal("28490000"), 5, true, null, null),
                "Flash Sale must reject 0% discount (flashPrice == sellPrice)");

        Instant startFuture = Instant.now().plusSeconds(3600);
        Instant endFuture = Instant.now().plusSeconds(7200);
        assertThrows(IllegalArgumentException.class,
                () -> fsSvc.configureFlashSale(501, new BigDecimal("26990000"), 5, true, endFuture, startFuture),
                "Flash Sale must reject endAt <= startAt");

        fsSvc.configureFlashSale(501, new BigDecimal("26990000"), 5, true, startFuture, endFuture);
        assertEquals("UPCOMING", ipad.getFlashSaleScheduleStatus());
        assertFalse(ipad.isFlashSaleEnabled(), "Upcoming Flash Sale should not yet be active on storefront");
        assertTrue(ipad.isFlashSaleConfigured(), "Upcoming Flash Sale should still show in Admin table");

        Instant activeStart = Instant.now().minusSeconds(600);
        Instant activeEnd = Instant.now().plusSeconds(3600);
        fsSvc.configureFlashSale(501, new BigDecimal("26990000"), 5, true, activeStart, activeEnd);
        assertEquals("ACTIVE", ipad.getFlashSaleScheduleStatus());
        assertTrue(ipad.isFlashSaleEnabled());
        assertEquals(activeEnd.toEpochMilli(), fsSvc.resolveActiveFlashEndEpochMs(List.of(ipadView)));
    }

    @Test
    void pagingSlidingWindowMaxFiveAndLikeNewIphone16RuleWorkAccurately() {
        // 1. Sliding window max 5 pages across 17 pages
        inventory.model.paging pg = new inventory.model.paging(10);
        pg.setCurrentPage(1);
        pg.setTotalRows(170L);
        assertEquals(17, pg.getTotalPages());
        assertEquals(List.of(1, 2, 3, 4, 5), pg.getVisiblePages());
        assertFalse(pg.isHasPrevJump());
        assertTrue(pg.isHasNextJump());

        pg.setCurrentPage(9);
        assertEquals(List.of(7, 8, 9, 10, 11), pg.getVisiblePages());
        assertTrue(pg.isHasPrevJump());
        assertTrue(pg.isHasNextJump());

        pg.setCurrentPage(17);
        assertEquals(List.of(13, 14, 15, 16, 17), pg.getVisiblePages());
        assertTrue(pg.isHasPrevJump());
        assertFalse(pg.isHasNextJump());

        inventory.model.paging smallPg = new inventory.model.paging(10);
        smallPg.setTotalRows(25L);
        assertEquals(List.of(1, 2, 3), smallPg.getVisiblePages());
        assertFalse(smallPg.isHasPrevJump());
        assertFalse(smallPg.isHasNextJump());

        // 2. Like New 99% rule: iPhone <= 15 = Like New 99%; iPhone 16/17/18, accessories, iPad, MacBook = Brand New 100%
        ProductInfo ip15pm = new ProductInfo();
        ip15pm.setId(1);
        ip15pm.setCode("IP15PM-256-TT");
        ip15pm.setName("iPhone 15 Pro Max 256GB Titan Tự Nhiên");
        ip15pm.setDescription("Máy chính hãng VN/A nguyên seal mới 100%. Thông số: Chip: A17 Pro | Tình trạng: Mới 100% nguyên seal");
        inventory.model.ShopProductView v15 = new inventory.model.ShopProductView(
                ip15pm, "iPhone", 1, new BigDecimal("26990000"), 5, 12, 5.0, 2);
        assertTrue(v15.isLikeNewProduct(), "iPhone 15 Pro Max must be Like New 99%");
        assertFalse(v15.getShortSummary().toLowerCase().contains("nguyên seal"), "Like New summary must strip nguyên seal");
        assertTrue(v15.getShortSummary().contains("Like New 99%"));
        assertTrue(v15.getSpecEntries().stream().anyMatch(e -> e[1].contains("kiểm định 32 bước")));

        ProductInfo ip16pm = new ProductInfo();
        ip16pm.setId(2);
        ip16pm.setCode("IP16PM-256-DT");
        ip16pm.setName("iPhone 16 Pro Max 256GB Titan Sa Mạc");
        ip16pm.setDescription("Máy chính hãng VN/A nguyên seal mới 100%.");
        inventory.model.ShopProductView v16 = new inventory.model.ShopProductView(
                ip16pm, "iPhone", 1, new BigDecimal("32990000"), 5, 12, 5.0, 2);
        assertFalse(v16.isLikeNewProduct(), "iPhone 16 Pro Max must be Brand New 100%");

        ProductInfo ip17pm = new ProductInfo();
        ip17pm.setId(3);
        ip17pm.setCode("IP17PM-256-TS");
        ip17pm.setName("iPhone 17 Pro Max 256GB Titan Bạc");
        inventory.model.ShopProductView v17 = new inventory.model.ShopProductView(
                ip17pm, "iPhone", 1, new BigDecimal("35990000"), 8, 12, 5.0, 1);
        assertFalse(v17.isLikeNewProduct(), "iPhone 17 Pro Max must stay Brand New 100%");

        ProductInfo case15 = new ProductInfo();
        case15.setId(4);
        case15.setCode("ACC-CASE-15PM");
        case15.setName("Ốp lưng Silicone MagSafe cho iPhone 15 Pro Max");
        inventory.model.ShopProductView vCase = new inventory.model.ShopProductView(
                case15, "Phụ kiện Apple", 4, new BigDecimal("1290000"), 20, 6, 5.0, 1);
        assertFalse(vCase.isLikeNewProduct(), "Accessories for iPhone 15 must NOT be marked Like New");
    }

    @Test
    void authRedirectGuardsAndInstallmentCompletionWorkAccurately() {
        // 1. Logged-in customer visiting /login or /register redirects to /shop (or safe customer redirect)
        UserService userService = mock(UserService.class);
        inventory.validate.loginValidator lv = mock(inventory.validate.loginValidator.class);
        inventory.controller.loginController loginCtrl = new inventory.controller.loginController(userService, lv);
        inventory.controller.RegisterController regCtrl = new inventory.controller.RegisterController(userService);

        MockHttpSession custSession = new MockHttpSession();
        User cust = new User();
        cust.setId(7);
        cust.setUserName("customer");
        Role custRole = new Role();
        custRole.setRoleName(constant.ROLE_CUSTOMER);
        custSession.setAttribute(constant.userInf, cust);
        custSession.setAttribute(constant.roleName, custRole);

        org.springframework.ui.ConcurrentModel m1 = new org.springframework.ui.ConcurrentModel();
        assertEquals("redirect:/shop", loginCtrl.showLoginForm(m1, custSession, "/dashboard"));
        assertEquals("redirect:/checkout", loginCtrl.showLoginForm(m1, custSession, "/checkout"));
        assertEquals("redirect:/shop", regCtrl.showRegisterForm(m1, custSession, "/dashboard"));

        // 2. RegisterController blocks open-redirect URLs like //evil.com or https://evil.com
        MockHttpSession anonSession = new MockHttpSession();
        org.springframework.ui.ConcurrentModel m2 = new org.springframework.ui.ConcurrentModel();
        assertEquals("redirect:/login",
                regCtrl.processRegister("newuser01", "Nguyễn Văn A", "a@test.com", "123456", "123456", "//evil.com", m2, anonSession));
        assertEquals("redirect:/login?redirect=%2Fcheckout",
                regCtrl.processRegister("newuser02", "Nguyễn Văn B", "b@test.com", "123456", "123456", "/checkout", m2, anonSession));

        // 3. OrderService INSTALLMENT completion marks PAID & non-VietQR transfer gives accurate message
        SalesOrderDAO orderDAO = mock(SalesOrderDAO.class);
        OrderService os = new OrderService(orderDAO, mock(productInfoDA0.class), mock(ProductinStockDAO.class),
                mock(UserDAO.class), mock(VoucherService.class), mock(InvoiceService.class),
                mock(ProductinStockService.class), mock(HistoryDAO.class));
        SalesOrder instOrder = new SalesOrder();
        instOrder.setId(8801);
        instOrder.setOrderCode("DH-20261213-8801");
        instOrder.setActiveFlag(1);
        instOrder.setCustomer(cust);
        instOrder.setPaymentMethod(constant.PAY_INSTALLMENT);
        instOrder.setPaymentStatus(constant.PAY_UNPAID);
        instOrder.setStatus(constant.ORDER_SHIPPING);
        when(orderDAO.findById(SalesOrder.class, 8801)).thenReturn(instOrder);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> os.confirmCustomerTransfer(8801, 7));
        assertTrue(ex.getMessage().contains("VietQR"), "Non-VietQR transfer message must mention VietQR, not COD");

        SalesOrder done = os.markCompleted(8801);
        assertEquals(constant.ORDER_COMPLETED, done.getStatus());
        assertEquals(constant.PAY_PAID, done.getPaymentStatus(), "Completing INSTALLMENT order must mark PAID");
    }

    @Test
    void defenseAuditV73GuardsWorkAccurately() {
        // 1. UserController blocks self-delete and root admin deletion
        UserService userService = mock(UserService.class);
        inventory.controller.UserController userCtrl = new inventory.controller.UserController(
                userService, mock(RoleService.class), mock(inventory.validate.UserValidator.class));

        User adminUser = new User();
        adminUser.setId(1);
        adminUser.setUserName("admin");
        User managerUser = new User();
        managerUser.setId(2);
        managerUser.setUserName("manager");
        when(userService.findById(1)).thenReturn(adminUser);
        when(userService.findById(2)).thenReturn(managerUser);

        MockHttpSession adminSession = new MockHttpSession();
        adminSession.setAttribute(constant.userInf, adminUser);
        assertEquals("redirect:/user/list", userCtrl.userDelete(adminSession, 1));
        assertNotNull(adminSession.getAttribute(constant.MSG_ERROR));
        verify(userService, never()).DeleteUser(any());

        MockHttpSession managerSession = new MockHttpSession();
        managerSession.setAttribute(constant.userInf, managerUser);
        assertEquals("redirect:/user/list", userCtrl.userDelete(managerSession, 1));
        assertTrue(String.valueOf(managerSession.getAttribute(constant.MSG_ERROR)).contains("admin"));
        verify(userService, never()).DeleteUser(any());

        // 2. ProductService blocks deleting SKU with positive stock & deleting Category with active products, and evicts catalog cache
        inventory.dao.CategoryDAO catDao = mock(inventory.dao.CategoryDAO.class);
        productInfoDA0 prodDao = mock(productInfoDA0.class);
        ProductinStockDAO stockDao = mock(ProductinStockDAO.class);
        ShopCatalogService catalogSvc = mock(ShopCatalogService.class);

        ProductService prodSvc = new ProductService(catDao, prodDao);
        prodSvc.setProductInStockDAO(stockDao);
        prodSvc.setCatalogService(catalogSvc);

        ProductInfo activeSku = new ProductInfo();
        activeSku.setId(10);
        activeSku.setCode("IP16PM");
        activeSku.setName("iPhone 16 Pro Max");
        activeSku.setActiveFlag(1);
        activeSku.setFlashSaleActive(1);
        ProductInStock posStock = new ProductInStock();
        posStock.setProduct(activeSku);
        posStock.setQty(5);

        when(prodDao.findById(ProductInfo.class, 10)).thenReturn(activeSku);
        when(stockDao.findByProperty("product.id", 10)).thenReturn(List.of(posStock));
        assertThrows(IllegalStateException.class, () -> prodSvc.delete(activeSku),
                "SKU with positive stock must not be soft-deleted");

        posStock.setQty(0);
        prodSvc.delete(activeSku);
        assertEquals(0, activeSku.getActiveFlag());
        assertEquals(0, activeSku.getFlashSaleActive());
        verify(catalogSvc, times(1)).evictCache();

        Category activeCat = new Category();
        activeCat.setId(1);
        activeCat.setName("iPhone");
        activeCat.setActiveFlag(1);
        when(catDao.findById(Category.class, 1)).thenReturn(activeCat);
        when(prodDao.findByProperty("cate.id", 1)).thenReturn(List.of(activeSku));
        assertThrows(IllegalStateException.class, () -> prodSvc.delete(activeCat),
                "Category with active products must not be deleted");

        // 3. ProductinStockService evicts catalog cache on stock adjustment
        ProductinStockDAO stockDao2 = mock(ProductinStockDAO.class);
        ShopCatalogService catalogSvc2 = mock(ShopCatalogService.class);
        ProductinStockService stockSvc = new ProductinStockService(stockDao2);
        stockSvc.setCatalogService(catalogSvc2);
        when(stockDao2.findByProperty("product.id", 10)).thenReturn(List.of(posStock));
        stockSvc.adjustStock(activeSku, 3, new BigDecimal("30000000"), true);
        assertEquals(3, posStock.getQty());
        verify(catalogSvc2, times(1)).evictCache();

        // 4. InvoiceService rejects qty <= 0 and negative price at service boundary
        InvoiceService invSvc = new InvoiceService(
                mock(inventory.dao.InvoiceDAO.class),
                mock(HistoryService.class),
                stockSvc,
                prodDao,
                mock(inventory.dao.SupplierDAO.class));
        Invoice badQtyInv = new Invoice();
        badQtyInv.setQty(0);
        badQtyInv.setPrice(new BigDecimal("1000000"));
        assertThrows(IllegalArgumentException.class, () -> invSvc.saveInvoice(badQtyInv));

        Invoice badPriceInv = new Invoice();
        badPriceInv.setQty(2);
        badPriceInv.setPrice(new BigDecimal("-500"));
        assertThrows(IllegalArgumentException.class, () -> invSvc.saveInvoice(badPriceInv));

        // 5. ProfileController validates email regex and blocks unchanged password
        UserDAO profUserDao = mock(UserDAO.class);
        inventory.controller.ProfileController profCtrl = new inventory.controller.ProfileController(mock(UserService.class), profUserDao);
        User profUser = new User();
        profUser.setId(4);
        profUser.setUserName("customer");
        profUser.setName("Phạm Minh Anh");
        profUser.setEmail("customer@inventorypro.vn");
        profUser.setPassword(inventory.utils.HashingPassword.hashPassword("123456"));
        when(profUserDao.findById(User.class, 4)).thenReturn(profUser);

        MockHttpSession profSession = new MockHttpSession();
        profSession.setAttribute(constant.userInf, profUser);
        assertEquals("redirect:/profile", profCtrl.updateProfile("Phạm Minh Anh", "invalid-email", profSession));
        assertTrue(String.valueOf(profSession.getAttribute(constant.MSG_ERROR)).contains("email"));
        verify(profUserDao, never()).update(any());

        MockHttpSession pwdSession = new MockHttpSession();
        pwdSession.setAttribute(constant.userInf, profUser);
        assertEquals("redirect:/profile", profCtrl.changePassword("123456", "123456", "123456", pwdSession));
        assertTrue(String.valueOf(pwdSession.getAttribute(constant.MSG_ERROR)).contains("trùng"));
        verify(profUserDao, never()).update(any());

        // 6. VoucherService formats min-order VND with Vietnamese dots & rejects negative maxDiscount
        inventory.dao.VoucherDAO vDao = mock(inventory.dao.VoucherDAO.class);
        Voucher vMin = new Voucher();
        vMin.setId(50);
        vMin.setCode("TEST10M");
        vMin.setName("Test 10M");
        vMin.setDiscountType(Voucher.TYPE_PERCENT);
        vMin.setDiscountValue(new BigDecimal("10"));
        vMin.setMinOrderAmount(new BigDecimal("10000000"));
        vMin.setUsageLimit(10);
        vMin.setUsedCount(0);
        vMin.setActiveFlag(1);
        when(vDao.findByCodeIgnoreCase("TEST10M")).thenReturn(List.of(vMin));

        VoucherService vSvc = new VoucherService(vDao);
        VoucherService.VoucherValidationResult minRes = vSvc.validateForOrder("TEST10M", new BigDecimal("2000000"));
        assertFalse(minRes.isValid());
        assertTrue(minRes.getMessage().contains("10.000.000 ₫"),
                "Min order message must use Vietnamese dot separator, got: " + minRes.getMessage());

        Voucher negCap = new Voucher();
        negCap.setCode("BADCAP");
        negCap.setName("Bad Cap");
        negCap.setDiscountType(Voucher.TYPE_PERCENT);
        negCap.setDiscountValue(new BigDecimal("10"));
        negCap.setMaxDiscount(new BigDecimal("-100000"));
        assertThrows(IllegalArgumentException.class, () -> vSvc.saveOrUpdate(negCap));
    }
}
