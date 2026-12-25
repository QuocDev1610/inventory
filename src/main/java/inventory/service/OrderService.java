package inventory.service;

import inventory.dao.HistoryDAO;
import inventory.dao.ProductinStockDAO;
import inventory.dao.SalesOrderDAO;
import inventory.dao.UserDAO;
import inventory.dao.entity.*;
import inventory.dao.productInfoDA0;
import inventory.model.ShopCartItem;
import inventory.model.ShopProductView;
import inventory.model.paging;
import inventory.utils.constant;
import org.hibernate.Hibernate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@Transactional(rollbackFor = Exception.class)
public class OrderService {
    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final SalesOrderDAO salesOrderDAO;
    private final productInfoDA0 productInfoDAO;
    private final ProductinStockDAO productInStockDAO;
    private final UserDAO userDAO;
    private final VoucherService voucherService;
    private final InvoiceService invoiceService;
    private final ProductinStockService productInStockService;
    private final HistoryDAO historyDAO;
    private final FlashSaleService flashSaleService;
    private MemberLoyaltyService memberLoyaltyService;
    private ShopCatalogService catalogService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setMemberLoyaltyService(MemberLoyaltyService memberLoyaltyService) {
        this.memberLoyaltyService = memberLoyaltyService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCatalogService(ShopCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    private void evictCatalogCache() {
        if (catalogService != null) {
            catalogService.evictCache();
        }
    }

    @Value("${app.payment.bank-id:MB}")
    private String bankId;

    @Value("${app.payment.bank-name:MB Bank (Ngân hàng Quân đội)}")
    private String bankName;

    @Value("${app.payment.account-no:038816102026}")
    private String accountNo;

    @Value("${app.payment.account-name:INVENTORY PRO STORE}")
    private String accountName;

    @org.springframework.beans.factory.annotation.Autowired
    public OrderService(SalesOrderDAO salesOrderDAO,
                        productInfoDA0 productInfoDAO,
                        ProductinStockDAO productInStockDAO,
                        UserDAO userDAO,
                        VoucherService voucherService,
                        InvoiceService invoiceService,
                        ProductinStockService productInStockService,
                        HistoryDAO historyDAO,
                        FlashSaleService flashSaleService) {
        this.salesOrderDAO = salesOrderDAO;
        this.productInfoDAO = productInfoDAO;
        this.productInStockDAO = productInStockDAO;
        this.userDAO = userDAO;
        this.voucherService = voucherService;
        this.invoiceService = invoiceService;
        this.productInStockService = productInStockService;
        this.historyDAO = historyDAO;
        this.flashSaleService = flashSaleService;
    }

    public OrderService(SalesOrderDAO salesOrderDAO,
                        productInfoDA0 productInfoDAO,
                        ProductinStockDAO productInStockDAO,
                        UserDAO userDAO,
                        VoucherService voucherService,
                        InvoiceService invoiceService,
                        ProductinStockService productInStockService,
                        HistoryDAO historyDAO) {
        this(salesOrderDAO, productInfoDAO, productInStockDAO, userDAO,
                voucherService, invoiceService, productInStockService, historyDAO, null);
    }

    public static class OrderStats {
        public long pendingCount;
        public long approvedOrShippingCount;
        public long completedCount;
        public long cancelledCount;
        public BigDecimal completedRevenue = BigDecimal.ZERO;
    }

    public static final BigDecimal INSTALLMENT_MIN_AMOUNT = new BigDecimal("3000000");

    public SalesOrder placeOrder(int customerId,
                                 List<ShopCartItem> cartItems,
                                 String receiverName,
                                 String receiverPhone,
                                 String shippingAddress,
                                 String note,
                                 String paymentMethod,
                                 String voucherCode) {
        return placeOrder(customerId, cartItems, receiverName, receiverPhone,
                shippingAddress, note, paymentMethod, voucherCode, false, null);
    }

    public SalesOrder placeOrder(int customerId,
                                 List<ShopCartItem> cartItems,
                                 String receiverName,
                                 String receiverPhone,
                                 String shippingAddress,
                                 String note,
                                 String paymentMethod,
                                 String voucherCode,
                                 boolean useRewardPoints) {
        return placeOrder(customerId, cartItems, receiverName, receiverPhone,
                shippingAddress, note, paymentMethod, voucherCode, useRewardPoints, null);
    }

    public SalesOrder placeOrder(int customerId,
                                 List<ShopCartItem> cartItems,
                                 String receiverName,
                                 String receiverPhone,
                                 String shippingAddress,
                                 String note,
                                 String paymentMethod,
                                 String voucherCode,
                                 boolean useRewardPoints,
                                 Integer installmentMonths) {
        if (cartItems == null || cartItems.isEmpty()) {
            throw new IllegalArgumentException("Giỏ hàng đang trống, vui lòng chọn sản phẩm trước khi đặt hàng.");
        }
        if (receiverName == null || receiverName.isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập họ tên người nhận hàng.");
        }
        if (receiverName.trim().length() < 2 || receiverName.trim().length() > 120) {
            throw new IllegalArgumentException("Họ tên người nhận cần từ 2 đến 120 ký tự.");
        }
        receiverPhone = receiverPhone == null ? "" : receiverPhone.replaceAll("[\\s().-]", "");
        if (receiverPhone.startsWith("+84")) receiverPhone = "0" + receiverPhone.substring(3);
        if (!receiverPhone.matches("0[35789][0-9]{8}")) {
            throw new IllegalArgumentException("Số điện thoại người nhận không hợp lệ.");
        }
        if (shippingAddress == null || shippingAddress.trim().length() < 8 || shippingAddress.trim().length() > 300) {
            throw new IllegalArgumentException("Địa chỉ giao hàng cần từ 8 đến 300 ký tự.");
        }
        if (note != null && note.trim().length() > 500) {
            throw new IllegalArgumentException("Ghi chú đơn hàng tối đa 500 ký tự.");
        }

        User customer = userDAO.findById(User.class, customerId);
        if (customer == null || !Integer.valueOf(1).equals(customer.getActiveFlag())) {
            throw new IllegalArgumentException("Tài khoản đặt hàng không hợp lệ.");
        }

        String payMethod;
        if (constant.PAY_VIETQR.equalsIgnoreCase(paymentMethod)) {
            payMethod = constant.PAY_VIETQR;
        } else if (constant.PAY_INSTALLMENT.equalsIgnoreCase(paymentMethod)) {
            payMethod = constant.PAY_INSTALLMENT;
        } else {
            payMethod = constant.PAY_COD;
        }

        Instant now = Instant.now();
        SalesOrder order = new SalesOrder();
        order.setOrderCode(generateUniqueOrderCode());
        order.setCustomer(customer);
        order.setReceiverName(receiverName.trim());
        order.setReceiverPhone(receiverPhone.trim());
        order.setShippingAddress(shippingAddress.trim());
        order.setNote(note != null ? note.trim() : "");
        order.setPaymentMethod(payMethod);
        order.setPaymentStatus(constant.PAY_UNPAID);
        order.setStatus(constant.ORDER_PENDING);
        order.setStockDeducted(Boolean.FALSE);
        order.setActiveFlag(1);
        order.setCreateDate(now);
        order.setUpdateDate(now);

        if (flashSaleService != null) {
            flashSaleService.releaseExpiredHoldsAt(System.currentTimeMillis());
        }

        BigDecimal subtotal = BigDecimal.ZERO;

        // Tổng hợp số lượng theo productId để tránh trùng dòng vượt tồn, đồng thời giữ thông tin phiên bản/màu sắc
        Map<Integer, Integer> mergedQty = new TreeMap<>();
        Map<Integer, ShopCartItem> sampleByProduct = new LinkedHashMap<>();
        for (ShopCartItem ci : cartItems) {
            if (ci.getProductId() == null || ci.getQty() <= 0) continue;
            mergedQty.merge(ci.getProductId(), ci.getQty(), Integer::sum);
            sampleByProduct.putIfAbsent(ci.getProductId(), ci);
        }
        if (mergedQty.isEmpty()) {
            throw new IllegalArgumentException("Giỏ hàng không có sản phẩm hợp lệ.");
        }

        for (Map.Entry<Integer, Integer> entry : mergedQty.entrySet()) {
            Integer productId = entry.getKey();
            int qty = entry.getValue();
            ShopCartItem sample = sampleByProduct.get(productId);

            ProductInfo product = productInfoDAO.findById(ProductInfo.class, productId);
            if (product == null || !Integer.valueOf(1).equals(product.getActiveFlag())) {
                throw new IllegalArgumentException("Có sản phẩm trong giỏ đã ngừng kinh doanh.");
            }

            productInfoDAO.lockForSale(product);
            List<ProductInStock> stocks = productInStockDAO.findByProperty("product.id", productId);
            ProductInStock stock = (stocks != null && !stocks.isEmpty()) ? stocks.get(0) : null;
            int available = (stock != null && stock.getQty() != null) ? stock.getQty() : 0;
            if (available < qty) {
                throw new IllegalStateException("Sản phẩm \"" + product.getName()
                        + "\" chỉ còn " + available + " chiếc trong kho, không đủ số lượng đặt (" + qty + ").");
            }

            BigDecimal costFallback = (stock != null) ? stock.getPrice() : BigDecimal.ZERO;
            BigDecimal baseUnitPrice = product.resolveSellPrice(costFallback);
            ShopProductView view = new ShopProductView(product,
                    product.getCate() != null ? product.getCate().getName() : "", null,
                    baseUnitPrice, available, product.getEffectiveWarrantyMonths(), 0, 0);
            String selectedStorage = (sample != null && sample.getSelectedStorage() != null)
                    ? sample.getSelectedStorage() : "";
            BigDecimal unitPrice = view.priceForStorage(selectedStorage);
            boolean defaultStorage = selectedStorage.isBlank()
                    || selectedStorage.equalsIgnoreCase(view.getDefaultStorageLabel());
            boolean flashApplied = false;
            if (sample != null && sample.isFlashClaimed()) {
                BigDecimal heldPrice = flashSaleService != null && sample.isFlashHoldActive() && defaultStorage
                        ? flashSaleService.heldPrice(sample.getFlashHoldTokens(), productId, qty) : null;
                if (heldPrice == null) {
                    throw new IllegalStateException("Suất Flash Sale đã thay đổi. Hãy kiểm tra lại giỏ hàng trước khi đặt.");
                }
                unitPrice = heldPrice;
                flashApplied = true;
            } else if (defaultStorage && product.getFlashSaleRemaining() >= qty
                    && product.resolveEffectiveFlashPrice(baseUnitPrice).compareTo(baseUnitPrice) < 0) {
                unitPrice = product.resolveEffectiveFlashPrice(baseUnitPrice);
                product.setFlashSaleSold(product.getEffectiveFlashSaleSold() + qty);
                product.setUpdateDate(now);
                productInfoDAO.update(product);
                flashApplied = true;
            }
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(qty));
            subtotal = subtotal.add(lineTotal);

            String displayName = buildCleanVariantDisplayName(sample.hasVariant() ? view.cartModelName() : product.getName(), sample);

            SalesOrderItem item = new SalesOrderItem();
            item.setProduct(product);
            item.setProductCode(product.getCode());
            item.setProductName(displayName.length() > 150 ? displayName.substring(0, 150) : displayName);
            item.setQty(qty);
            item.setUnitPrice(unitPrice);
            item.setFlashSaleApplied(flashApplied);
            item.setLineTotal(lineTotal);
            item.setWarrantyMonths(product.getEffectiveWarrantyMonths());
            item.setActiveFlag(1);
            item.setCreateDate(now);
            item.setUpdateDate(now);
            order.addItem(item);
        }

        BigDecimal discount = BigDecimal.ZERO;
        if (voucherCode != null && !voucherCode.isBlank()) {
            VoucherService.VoucherValidationResult vr = voucherService.validateForOrder(voucherCode, subtotal, customerId, receiverPhone);
            if (vr == null) {
                vr = voucherService.validateForOrder(voucherCode, subtotal);
            }
            if (!vr.isValid()) {
                throw new IllegalArgumentException(vr.getMessage());
            }
            discount = vr.getDiscountAmount();
            order.setVoucherCode(vr.getVoucher().getCode());
            voucherService.incrementUsage(vr.getVoucher());
        }

        BigDecimal afterVoucher = subtotal.subtract(discount).max(BigDecimal.ZERO);
        BigDecimal memberDiscount = BigDecimal.ZERO;
        int pointsUsed = 0;
        BigDecimal pointsDiscount = BigDecimal.ZERO;
        StringBuilder loyaltyNote = new StringBuilder();

        if (memberLoyaltyService != null) {
            MemberLoyaltyService.MemberLoyaltyProfile loyalty = memberLoyaltyService.getProfile(customerId);
            memberDiscount = memberLoyaltyService.calculateTierDiscount(loyalty, afterVoucher);
            if (memberDiscount.signum() > 0) {
                loyaltyNote.append("[Ưu đãi ").append(loyalty.getTierName())
                        .append(" -").append(loyalty.getDiscountPercent()).append("%]");
            }
            if (useRewardPoints) {
                BigDecimal remaining = afterVoucher.subtract(memberDiscount).max(BigDecimal.ZERO);
                MemberLoyaltyService.PointsRedemptionPreview preview =
                        memberLoyaltyService.calculatePointsRedemption(loyalty, subtotal, remaining);
                pointsUsed = preview.getPointsUsed();
                pointsDiscount = preview.getDiscountAmount();
                if (pointsUsed > 0) {
                    if (loyaltyNote.length() > 0) loyaltyNote.append(" ");
                    loyaltyNote.append("[Đổi ").append(pointsUsed).append(" điểm thưởng]");
                }
            }
        }

        BigDecimal totalMemberLoyaltyDiscount = memberDiscount.add(pointsDiscount);
        BigDecimal totalDiscount = discount.add(totalMemberLoyaltyDiscount).min(subtotal);
        BigDecimal total = subtotal.subtract(totalDiscount).max(BigDecimal.ZERO);

        if (constant.PAY_INSTALLMENT.equals(payMethod)) {
            if (total.compareTo(INSTALLMENT_MIN_AMOUNT) < 0) {
                throw new IllegalArgumentException("Phương thức Trả góp 0% chỉ áp dụng cho đơn hàng từ 3.000.000 ₫ trở lên.");
            }
            int months = (installmentMonths != null && (installmentMonths == 3 || installmentMonths == 6 || installmentMonths == 12))
                    ? installmentMonths : 6;
            BigDecimal monthly = total.divide(BigDecimal.valueOf(months), 0, java.math.RoundingMode.HALF_UP);
            if (loyaltyNote.length() > 0) loyaltyNote.append(" ");
            loyaltyNote.append("[Trả góp 0% · ").append(months).append(" tháng (~")
                    .append(String.format(Locale.forLanguageTag("vi-VN"), "%,d", monthly.longValue()).replace(',', '.'))
                    .append(" ₫/tháng)]");
        }

        if (loyaltyNote.length() > 0) {
            String baseNote = order.getNote() != null ? order.getNote().trim() : "";
            String combined = baseNote.isEmpty() ? loyaltyNote.toString() : baseNote + " · " + loyaltyNote;
            order.setNote(combined.length() > 500 ? combined.substring(0, 500) : combined);
        }

        order.setSubtotal(subtotal);
        order.setMemberDiscountAmount(totalMemberLoyaltyDiscount);
        order.setPointsRedeemed(pointsUsed);
        order.setDiscountAmount(totalDiscount);
        order.setTotalAmount(total);

        salesOrderDAO.save(order);
        for (ShopCartItem line : sampleByProduct.values()) {
            if (line.isFlashClaimed()) {
                flashSaleService.confirmHolds(line.getFlashHoldTokens(), line.getProductId(), line.getQty());
            }
        }
        evictCatalogCache();
        initializeOrder(order);
        log.info("Placed sales order code={} customer={} items={} total={}",
                order.getOrderCode(), customer.getUserName(), order.getItems().size(), total);
        return order;
    }

    public SalesOrder confirmCustomerTransfer(int orderId, int customerId) {
        SalesOrder order = salesOrderDAO.findById(SalesOrder.class, orderId);
        if (order == null || !Integer.valueOf(1).equals(order.getActiveFlag())) {
            throw new IllegalArgumentException("Không tìm thấy đơn hàng.");
        }
        if (order.getCustomer() == null || !Objects.equals(order.getCustomer().getId(), customerId)) {
            throw new IllegalArgumentException("Bạn không có quyền thao tác trên đơn hàng này.");
        }
        if (!constant.PAY_VIETQR.equals(order.getPaymentMethod())) {
            throw new IllegalArgumentException("Đơn hàng này không sử dụng hình thức chuyển khoản VietQR.");
        }
        if (constant.ORDER_CANCELLED.equals(order.getStatus())) {
            throw new IllegalStateException("Đơn hàng đã bị hủy.");
        }
        if (!constant.PAY_PAID.equals(order.getPaymentStatus())) {
            order.setPaymentStatus(constant.PAY_AWAITING_CONFIRM);
            order.setUpdateDate(Instant.now());
            salesOrderDAO.update(order);
        }
        initializeOrder(order);
        return order;
    }

    public SalesOrder confirmPayment(int orderId, String adminName) {
        SalesOrder order = salesOrderDAO.findById(SalesOrder.class, orderId);
        if (order == null || !Integer.valueOf(1).equals(order.getActiveFlag())) {
            throw new IllegalArgumentException("Không tìm thấy đơn hàng.");
        }
        if (constant.ORDER_CANCELLED.equals(order.getStatus())) {
            throw new IllegalStateException("Không thể xác nhận thanh toán cho đơn đã hủy.");
        }
        if (constant.PAY_COD.equals(order.getPaymentMethod()) && !constant.ORDER_COMPLETED.equals(order.getStatus())) {
            throw new IllegalStateException("Đơn thanh toán COD chỉ được xác nhận Đã thanh toán sau khi giao hàng thành công (Hoàn thành) và đối soát tiền thu hộ.");
        }
        order.setPaymentStatus(constant.PAY_PAID);
        order.setUpdateDate(Instant.now());
        salesOrderDAO.update(order);
        log.info("Confirmed payment for order={} by={}", order.getOrderCode(), adminName);
        initializeOrder(order);
        return order;
    }

    /**
     * Duyệt đơn hàng và xuất kho tự động trong 1 giao dịch ACID:
     * Mỗi dòng hàng sinh 1 Phiếu xuất kho (Invoice type=2) qua InvoiceService.saveInvoice -> tự trừ tồn & ghi History.
     * Nếu bất kỳ món nào không đủ tồn -> ném lỗi và rollback toàn bộ!
     */
    public SalesOrder approveOrder(int orderId, String adminName) throws Exception {
        SalesOrder order = salesOrderDAO.findById(SalesOrder.class, orderId);
        if (order == null || !Integer.valueOf(1).equals(order.getActiveFlag())) {
            throw new IllegalArgumentException("Không tìm thấy đơn hàng.");
        }
        if (!constant.ORDER_PENDING.equals(order.getStatus())) {
            throw new IllegalStateException("Chỉ có thể duyệt đơn hàng đang ở trạng thái Chờ duyệt.");
        }
        if (Boolean.TRUE.equals(order.getStockDeducted())) {
            throw new IllegalStateException("Đơn hàng này đã được xuất kho trước đó.");
        }

        initializeOrder(order);
        if (order.getItems() == null || order.getItems().isEmpty()) {
            throw new IllegalStateException("Đơn hàng không có sản phẩm nào để xuất kho.");
        }

        int lineIdx = 1;
        for (SalesOrderItem item : order.getItems()) {
            Invoice issueInvoice = new Invoice();
            issueInvoice.setCode("XK-" + order.getOrderCode() + "-" + lineIdx++);
            issueInvoice.setType(constant.MSG_GOODS_ISSUES);
            issueInvoice.setProduct(item.getProduct());
            issueInvoice.setQty(item.getQty());
            issueInvoice.setPrice(item.getUnitPrice());
            invoiceService.saveInvoice(issueInvoice);
        }

        Instant now = Instant.now();
        order.setStatus(constant.ORDER_APPROVED);
        order.setStockDeducted(Boolean.TRUE);
        order.setApprovedBy(adminName != null ? adminName : "admin");
        order.setApprovedAt(now);
        order.setUpdateDate(now);
        salesOrderDAO.update(order);
        evictCatalogCache();

        log.info("Approved and dispatched sales order={} by={} lines={}",
                order.getOrderCode(), adminName, order.getItems().size());
        return order;
    }

    public SalesOrder markShipping(int orderId) {
        SalesOrder order = salesOrderDAO.findById(SalesOrder.class, orderId);
        if (order == null || !Integer.valueOf(1).equals(order.getActiveFlag())) {
            throw new IllegalArgumentException("Không tìm thấy đơn hàng.");
        }
        if (!constant.ORDER_APPROVED.equals(order.getStatus())) {
            throw new IllegalStateException("Đơn hàng cần được duyệt xuất kho trước khi chuyển sang Đang giao.");
        }
        order.setStatus(constant.ORDER_SHIPPING);
        order.setUpdateDate(Instant.now());
        salesOrderDAO.update(order);
        initializeOrder(order);
        return order;
    }

    public SalesOrder markCompleted(int orderId) {
        SalesOrder order = salesOrderDAO.findById(SalesOrder.class, orderId);
        if (order == null || !Integer.valueOf(1).equals(order.getActiveFlag())) {
            throw new IllegalArgumentException("Không tìm thấy đơn hàng.");
        }
        if (!constant.ORDER_APPROVED.equals(order.getStatus()) && !constant.ORDER_SHIPPING.equals(order.getStatus())) {
            throw new IllegalStateException("Chỉ có thể hoàn thành đơn đã duyệt xuất kho hoặc đang giao.");
        }
        order.setStatus(constant.ORDER_COMPLETED);
        if (constant.PAY_COD.equals(order.getPaymentMethod())
                || constant.PAY_INSTALLMENT.equals(order.getPaymentMethod())
                || constant.PAY_AWAITING_CONFIRM.equals(order.getPaymentStatus())) {
            order.setPaymentStatus(constant.PAY_PAID);
        }
        order.setUpdateDate(Instant.now());
        salesOrderDAO.update(order);
        initializeOrder(order);
        return order;
    }

    /**
     * Hủy đơn hàng:
     * - Nếu customerId != null: chỉ chủ đơn được hủy khi đơn còn PENDING.
     * - Nếu đơn đã xuất kho (stockDeducted = true): tự động hoàn lại tồn kho + ghi History.
     * - Hoàn lại lượt sử dụng Voucher (nếu có).
     */
    public SalesOrder cancelOrder(int orderId, String reason, String actorName, Integer customerIdIfSelf) {
        SalesOrder order = salesOrderDAO.findById(SalesOrder.class, orderId);
        if (order == null || !Integer.valueOf(1).equals(order.getActiveFlag())) {
            throw new IllegalArgumentException("Không tìm thấy đơn hàng.");
        }
        if (customerIdIfSelf != null) {
            if (order.getCustomer() == null || !Objects.equals(order.getCustomer().getId(), customerIdIfSelf)) {
                throw new IllegalArgumentException("Bạn không có quyền hủy đơn hàng này.");
            }
            if (!constant.ORDER_PENDING.equals(order.getStatus())) {
                throw new IllegalStateException("Đơn hàng đã được xử lý xuất kho, vui lòng liên hệ cửa hàng để hỗ trợ.");
            }
        }
        if (constant.ORDER_CANCELLED.equals(order.getStatus())) {
            throw new IllegalStateException("Đơn hàng này đã bị hủy trước đó.");
        }
        if (constant.ORDER_COMPLETED.equals(order.getStatus())) {
            throw new IllegalStateException("Không thể hủy đơn hàng đã hoàn thành.");
        }

        initializeOrder(order);
        Instant now = Instant.now();

        if (Boolean.TRUE.equals(order.getStockDeducted()) && order.getItems() != null) {
            for (SalesOrderItem item : order.getItems()) {
                productInStockService.adjustStock(item.getProduct(), item.getQty(), null, false);

                History h = new History();
                h.setActionName("Hoàn kho hủy đơn " + order.getOrderCode());
                h.setType(constant.MSG_GOODS_RECIEPT);
                h.setProduct(item.getProduct());
                h.setQty(item.getQty());
                h.setPrice(item.getUnitPrice());
                h.setActiveFlag(1);
                h.setCreateDate(now);
                h.setUpdateDate(now);
                historyDAO.save(h);
            }
            order.setStockDeducted(Boolean.FALSE);
        }

        if (order.getVoucherCode() != null && !order.getVoucherCode().isBlank()) {
            voucherService.decrementUsageByCode(order.getVoucherCode());
        }

        // Hoàn lại suất Flash Sale đã tiêu thụ nếu đơn hủy có sản phẩm mua ở giá Flash Sale
        if (flashSaleService != null && order.getItems() != null) {
            for (SalesOrderItem item : order.getItems()) {
                ProductInfo prod = item.getProduct();
                if (prod != null && prod.isFlashSaleEnabled() && prod.getEffectiveFlashSaleSold() > 0) {
                    // Older orders have no marker. Only infer a sale from an exact match.
                    boolean legacyDeal = item.getFlashSaleApplied() == null && prod.getFlashSalePrice() != null
                            && prod.getFlashSalePrice().compareTo(item.getUnitPrice()) == 0;
                    if (Boolean.TRUE.equals(item.getFlashSaleApplied()) || legacyDeal) {
                        flashSaleService.releaseFlashSaleUnits(prod, item.getQty());
                    }
                }
            }
        }

        order.setStatus(constant.ORDER_CANCELLED);
        String cleanReason = (reason != null && !reason.isBlank()) ? reason.trim() : "Hủy bởi " + actorName;
        order.setCancelReason(cleanReason);
        order.setUpdateDate(now);
        salesOrderDAO.update(order);
        evictCatalogCache();

        log.info("Cancelled sales order={} by={} reason={}", order.getOrderCode(), actorName, cleanReason);
        return order;
    }

    @Transactional(readOnly = true)
    public SalesOrder findById(int id) {
        SalesOrder order = salesOrderDAO.findById(SalesOrder.class, id);
        if (order == null || !Integer.valueOf(1).equals(order.getActiveFlag())) {
            return null;
        }
        initializeOrder(order);
        return order;
    }

    @Transactional(readOnly = true)
    public SalesOrder findByOrderCode(String orderCode) {
        SalesOrder order = salesOrderDAO.findByOrderCode(orderCode);
        if (order != null) {
            initializeOrder(order);
        }
        return order;
    }

    @Transactional(readOnly = true)
    public List<SalesOrder> findByCustomerId(int customerId) {
        Map<String, Object> params = Map.of("uid", customerId);
        List<SalesOrder> list = salesOrderDAO.findAll(" and model.customer.id = :uid order by model.createDate desc", params, null);
        if (list != null) {
            list.forEach(this::initializeOrder);
        }
        return list != null ? list : List.of();
    }

    @Transactional(readOnly = true)
    public List<SalesOrder> findAllAdmin(String keyword, String status, paging paging) {
        return findAllAdmin(keyword, status, "ALL", paging);
    }

    @Transactional(readOnly = true)
    public List<SalesOrder> findAllAdmin(String keyword, String status, String payment, paging paging) {
        StringBuilder q = new StringBuilder();
        Map<String, Object> params = new HashMap<>();
        if (keyword != null && !keyword.isBlank()) {
            q.append(" and (upper(model.orderCode) like :kwUpper or lower(model.receiverName) like :kwLower or model.receiverPhone like :kwRaw)");
            params.put("kwUpper", "%" + keyword.trim().toUpperCase() + "%");
            params.put("kwLower", "%" + keyword.trim().toLowerCase() + "%");
            params.put("kwRaw", "%" + keyword.trim() + "%");
        }
        if ("IN_TRANSIT".equalsIgnoreCase(status)) {
            q.append(" and model.status in (:approved, :shipping)");
            params.put("approved", constant.ORDER_APPROVED);
            params.put("shipping", constant.ORDER_SHIPPING);
        } else if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            q.append(" and model.status = :status");
            params.put("status", status.trim().toUpperCase());
        }
        if (payment != null && !payment.isBlank() && !"ALL".equalsIgnoreCase(payment)) {
            q.append(" and model.paymentStatus = :payment");
            params.put("payment", payment.trim().toUpperCase(Locale.ROOT));
        }
        q.append(" order by model.createDate desc, model.id desc");
        List<SalesOrder> list = salesOrderDAO.findAll(q.toString(), params, paging);
        if (list != null) {
            list.forEach(this::initializeOrder);
        }
        return list != null ? list : List.of();
    }

    @Transactional(readOnly = true)
    public OrderStats getOrderStats() {
        OrderStats stats = new OrderStats();
        List<SalesOrder> all = salesOrderDAO.findAll("", null, null);
        if (all == null) return stats;
        for (SalesOrder o : all) {
            if (constant.ORDER_PENDING.equals(o.getStatus())) {
                stats.pendingCount++;
            } else if (constant.ORDER_APPROVED.equals(o.getStatus()) || constant.ORDER_SHIPPING.equals(o.getStatus())) {
                stats.approvedOrShippingCount++;
            } else if (constant.ORDER_COMPLETED.equals(o.getStatus())) {
                stats.completedCount++;
                if (o.getTotalAmount() != null) {
                    stats.completedRevenue = stats.completedRevenue.add(o.getTotalAmount());
                }
            } else if (constant.ORDER_CANCELLED.equals(o.getStatus())) {
                stats.cancelledCount++;
            }
        }
        return stats;
    }

    public Map<String, String> buildVietQrInfo(SalesOrder order) {
        Map<String, String> info = new LinkedHashMap<>();
        long amount = order.getTotalAmount() != null ? order.getTotalAmount().longValue() : 0L;
        String addInfo = order.getOrderCode();
        String qrUrl = "https://img.vietqr.io/image/" + urlEncode(bankId) + "-" + urlEncode(accountNo)
                + "-compact2.png?amount=" + amount
                + "&addInfo=" + urlEncode(addInfo)
                + "&accountName=" + urlEncode(accountName);
        info.put("bankId", bankId);
        info.put("bankName", bankName);
        info.put("accountNo", accountNo);
        info.put("accountName", accountName);
        info.put("transferContent", addInfo);
        info.put("amount", String.valueOf(amount));
        info.put("qrUrl", qrUrl);
        return info;
    }

    /**
     * Tránh lặp lại phiên bản bộ nhớ/màu sắc nếu tên sản phẩm gốc đã chứa sẵn (vd: "iPhone 16 128GB Xanh Lưu Ly").
     */
    public static String buildCleanVariantDisplayName(String baseName, ShopCartItem sample) {
        String safeBase = baseName != null ? baseName.trim() : "Sản phẩm";
        if (sample == null || !sample.hasVariant()) {
            return safeBase.length() > 240 ? safeBase.substring(0, 240) : safeBase;
        }
        String lowerBase = safeBase.toLowerCase(Locale.ROOT);
        List<String> extraParts = new ArrayList<>();
        String storage = sample.getSelectedStorage() != null ? sample.getSelectedStorage().trim() : "";
        String color = sample.getSelectedColor() != null ? sample.getSelectedColor().trim() : "";
        if (!storage.isEmpty() && !lowerBase.contains(storage.toLowerCase(Locale.ROOT))) {
            extraParts.add(storage);
        }
        if (!color.isEmpty() && !lowerBase.contains(color.toLowerCase(Locale.ROOT))) {
            extraParts.add(color);
        }
        if (extraParts.isEmpty()) {
            return safeBase.length() > 240 ? safeBase.substring(0, 240) : safeBase;
        }
        String displayName = safeBase + " (" + String.join(" · ", extraParts) + ")";
        return displayName.length() > 240 ? displayName.substring(0, 240) : displayName;
    }

    /**
     * Xác nhận thanh toán tự động từ Webhook ngân hàng (SePay / Casso / PayOS) khi số tiền khớp đơn hàng.
     */
    public SalesOrder confirmOrderPaymentByWebhook(String orderCode, BigDecimal paidAmount, String transactionRef) {
        if (orderCode == null || orderCode.isBlank()) {
            throw new IllegalArgumentException("Thiếu mã đơn hàng trong dữ liệu webhook.");
        }
        SalesOrder order = salesOrderDAO.findByOrderCode(orderCode.trim().toUpperCase(Locale.ROOT));
        if (order == null || !Integer.valueOf(1).equals(order.getActiveFlag())) {
            throw new IllegalArgumentException("Không tìm thấy đơn hàng " + orderCode + ".");
        }
        if (constant.ORDER_CANCELLED.equals(order.getStatus())) {
            throw new IllegalStateException("Đơn hàng " + order.getOrderCode() + " đã hủy.");
        }
        if (constant.PAY_PAID.equals(order.getPaymentStatus())) {
            initializeOrder(order);
            return order;
        }
        BigDecimal required = order.getTotalAmount() != null ? order.getTotalAmount() : BigDecimal.ZERO;
        if (paidAmount == null || paidAmount.compareTo(required) < 0) {
            throw new IllegalArgumentException("Số tiền chuyển khoản chưa đủ theo tổng đơn hàng.");
        }
        order.setPaymentStatus(constant.PAY_PAID);
        order.setUpdateDate(Instant.now());
        if (transactionRef != null && !transactionRef.isBlank()) {
            String baseNote = order.getNote() != null ? order.getNote().trim() : "";
            String refTag = "[Auto-VietQR #" + transactionRef.trim() + "]";
            if (!baseNote.contains(refTag)) {
                String merged = baseNote.isEmpty() ? refTag : baseNote + " · " + refTag;
                order.setNote(merged.length() > 500 ? merged.substring(0, 500) : merged);
            }
        }
        salesOrderDAO.update(order);
        initializeOrder(order);
        log.info("Auto-confirmed VietQR payment via webhook orderCode={} amount={} ref={}",
                order.getOrderCode(), paidAmount, transactionRef);
        return order;
    }

    private void initializeOrder(SalesOrder order) {
        if (order == null) return;
        Hibernate.initialize(order.getCustomer());
        Hibernate.initialize(order.getItems());
        if (order.getItems() != null) {
            for (SalesOrderItem item : order.getItems()) {
                Hibernate.initialize(item.getProduct());
            }
        }
    }

    private String generateUniqueOrderCode() {
        String datePart = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        for (int attempt = 0; attempt < 10; attempt++) {
            int rand = 1000 + new Random().nextInt(9000);
            String candidate = "DH-" + datePart + "-" + rand;
            if (salesOrderDAO.findByOrderCode(candidate) == null) {
                return candidate;
            }
        }
        return "DH-" + datePart + "-" + (System.currentTimeMillis() % 100000);
    }

    private String urlEncode(String val) {
        return URLEncoder.encode(val != null ? val : "", StandardCharsets.UTF_8);
    }
}
