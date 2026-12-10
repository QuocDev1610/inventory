package inventory.service;

import inventory.dao.SalesOrderDAO;
import inventory.dao.ServiceTicketDAO;
import inventory.dao.UserDAO;
import inventory.dao.entity.ProductInfo;
import inventory.dao.entity.SalesOrder;
import inventory.dao.entity.SalesOrderItem;
import inventory.dao.entity.ServiceTicket;
import inventory.dao.entity.User;
import inventory.dao.productInfoDA0;
import inventory.model.paging;
import inventory.utils.constant;
import org.hibernate.Hibernate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Transactional
public class ServiceTicketService {
    private static final Logger log = LoggerFactory.getLogger(ServiceTicketService.class);

    private final ServiceTicketDAO ticketDAO;
    private final SalesOrderDAO salesOrderDAO;
    private final productInfoDA0 productInfoDAO;
    private final UserDAO userDAO;

    public ServiceTicketService(ServiceTicketDAO ticketDAO,
                                SalesOrderDAO salesOrderDAO,
                                productInfoDA0 productInfoDAO,
                                UserDAO userDAO) {
        this.ticketDAO = ticketDAO;
        this.salesOrderDAO = salesOrderDAO;
        this.productInfoDAO = productInfoDAO;
        this.userDAO = userDAO;
    }

    public static class WarrantyItemRecord {
        private final Integer productId;
        private final String productCode;
        private final String productName;
        private final int qty;
        private final int warrantyMonths;
        private final LocalDate purchaseDate;
        private final LocalDate expiryDate;
        private final long remainingDays;
        private final boolean inWarranty;

        public WarrantyItemRecord(Integer productId, String productCode, String productName, int qty,
                                  int warrantyMonths, LocalDate purchaseDate, LocalDate expiryDate,
                                  long remainingDays, boolean inWarranty) {
            this.productId = productId;
            this.productCode = productCode;
            this.productName = productName;
            this.qty = qty;
            this.warrantyMonths = warrantyMonths;
            this.purchaseDate = purchaseDate;
            this.expiryDate = expiryDate;
            this.remainingDays = remainingDays;
            this.inWarranty = inWarranty;
        }

        public Integer getProductId() { return productId; }
        public String getProductCode() { return productCode; }
        public String getProductName() { return productName; }
        public int getQty() { return qty; }
        public int getWarrantyMonths() { return warrantyMonths; }
        public LocalDate getPurchaseDate() { return purchaseDate; }
        public LocalDate getExpiryDate() { return expiryDate; }
        public long getRemainingDays() { return remainingDays; }
        public boolean isInWarranty() { return inWarranty; }
        public int getRemainingPercent() {
            if (!inWarranty || remainingDays <= 0) return 0;
            long totalDays = Math.max(1L, ChronoUnit.DAYS.between(purchaseDate, expiryDate));
            return (int) Math.max(4L, Math.min(100L, Math.round((remainingDays * 100.0) / totalDays)));
        }
    }

    public static class WarrantyLookupResult {
        private final boolean found;
        private final String message;
        private final SalesOrder order;
        private final List<WarrantyItemRecord> items;

        public WarrantyLookupResult(boolean found, String message, SalesOrder order, List<WarrantyItemRecord> items) {
            this.found = found;
            this.message = message;
            this.order = order;
            this.items = items != null ? items : List.of();
        }

        public boolean isFound() { return found; }
        public String getMessage() { return message; }
        public SalesOrder getOrder() { return order; }
        public List<WarrantyItemRecord> getItems() { return items; }
    }

    @Transactional(readOnly = true)
    public WarrantyLookupResult lookupWarranty(String orderCode, String phone) {
        if (orderCode == null || orderCode.isBlank() || phone == null || phone.isBlank()) {
            return new WarrantyLookupResult(false, "Vui lòng nhập đầy đủ Mã đơn hàng và Số điện thoại đặt hàng.", null, List.of());
        }
        SalesOrder order = salesOrderDAO.findByOrderCode(orderCode);
        if (order == null) {
            return new WarrantyLookupResult(false, "Không tìm thấy đơn hàng mang mã " + orderCode.trim().toUpperCase() + ".", null, List.of());
        }

        String normalizedInputPhone = normalizeDigits(phone);
        String normalizedOrderPhone = normalizeDigits(order.getReceiverPhone());
        if (normalizedInputPhone.isEmpty() || !normalizedInputPhone.equals(normalizedOrderPhone)) {
            return new WarrantyLookupResult(false, "Số điện thoại không trùng khớp với đơn hàng " + order.getOrderCode() + ".", null, List.of());
        }

        if (constant.ORDER_CANCELLED.equals(order.getStatus())) {
            return new WarrantyLookupResult(false, "Đơn hàng " + order.getOrderCode() + " đã bị hủy nên không áp dụng bảo hành.", order, List.of());
        }
        if (constant.ORDER_PENDING.equals(order.getStatus())) {
            return new WarrantyLookupResult(false, "Đơn hàng " + order.getOrderCode() + " đang chờ duyệt xuất kho. Bảo hành sẽ được kích hoạt ngay khi xuất kho.", order, List.of());
        }

        Hibernate.initialize(order.getItems());
        Instant baseTime = order.getApprovedAt() != null ? order.getApprovedAt() : order.getCreateDate();
        LocalDate startDate = baseTime.atZone(ZoneId.systemDefault()).toLocalDate();
        LocalDate today = LocalDate.now();

        List<WarrantyItemRecord> records = new ArrayList<>();
        for (SalesOrderItem item : order.getItems()) {
            Hibernate.initialize(item.getProduct());
            int months = (item.getWarrantyMonths() != null && item.getWarrantyMonths() > 0) ? item.getWarrantyMonths() : 12;
            LocalDate expiry = startDate.plusMonths(months);
            long remaining = ChronoUnit.DAYS.between(today, expiry);
            records.add(new WarrantyItemRecord(
                    item.getProduct() != null ? item.getProduct().getId() : null,
                    item.getProductCode(),
                    item.getProductName(),
                    item.getQty() != null ? item.getQty() : 1,
                    months,
                    startDate,
                    expiry,
                    Math.max(0, remaining),
                    remaining >= 0
            ));
        }

        return new WarrantyLookupResult(true, "Tìm thấy thông tin bảo hành cho đơn hàng " + order.getOrderCode() + ".", order, records);
    }

    public ServiceTicket submitTicket(Integer userId,
                                      String orderCode,
                                      Integer productId,
                                      String serviceType,
                                      String customerName,
                                      String customerPhone,
                                      String serialNumber,
                                      String issueDescription) {
        if (customerName == null || customerName.isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập họ tên khách hàng.");
        }
        if (customerPhone == null || !customerPhone.trim().matches("^[0-9+\\-\\s().]{8,20}$")) {
            throw new IllegalArgumentException("Số điện thoại liên hệ không hợp lệ.");
        }
        if (issueDescription == null || issueDescription.trim().length() < 10) {
            throw new IllegalArgumentException("Vui lòng mô tả chi tiết tình trạng sản phẩm / yêu cầu (tối thiểu 10 ký tự).");
        }

        ServiceTicket ticket = new ServiceTicket();
        ticket.setTicketCode(generateUniqueTicketCode());
        if (userId != null) {
            User u = userDAO.findById(User.class, userId);
            if (u != null) ticket.setUser(u);
        }
        if (productId != null && productId > 0) {
            ProductInfo p = productInfoDAO.findById(ProductInfo.class, productId);
            if (p != null) ticket.setProduct(p);
        }

        String normalizedType = Set.of(
                ServiceTicket.TYPE_WARRANTY,
                ServiceTicket.TYPE_REPAIR,
                ServiceTicket.TYPE_CONSULT,
                ServiceTicket.TYPE_RETURN
        ).contains(serviceType != null ? serviceType.toUpperCase() : "")
                ? serviceType.toUpperCase()
                : ServiceTicket.TYPE_WARRANTY;

        Instant now = Instant.now();
        ticket.setOrderCode(orderCode != null ? orderCode.trim().toUpperCase() : "");
        ticket.setServiceType(normalizedType);
        ticket.setCustomerName(customerName.trim());
        ticket.setCustomerPhone(customerPhone.trim());
        ticket.setSerialNumber(serialNumber != null ? serialNumber.trim().toUpperCase() : "");
        ticket.setIssueDescription(issueDescription.trim());
        ticket.setStatus(constant.TICKET_OPEN);
        ticket.setActiveFlag(1);
        ticket.setCreateDate(now);
        ticket.setUpdateDate(now);

        ticketDAO.save(ticket);
        log.info("Submitted service ticket code={} type={} phone={}",
                ticket.getTicketCode(), ticket.getServiceType(), ticket.getCustomerPhone());
        return ticket;
    }

    @Transactional(readOnly = true)
    public List<ServiceTicket> findByUserId(int userId) {
        return ticketDAO.findByUserId(userId);
    }

    @Transactional(readOnly = true)
    public List<ServiceTicket> findAllAdmin(String keyword, String status, paging paging) {
        StringBuilder q = new StringBuilder();
        Map<String, Object> params = new HashMap<>();
        if (keyword != null && !keyword.isBlank()) {
            q.append(" and (upper(model.ticketCode) like :kwUpper or upper(model.orderCode) like :kwUpper or lower(model.customerName) like :kwLower or model.customerPhone like :kwRaw)");
            params.put("kwUpper", "%" + keyword.trim().toUpperCase() + "%");
            params.put("kwLower", "%" + keyword.trim().toLowerCase() + "%");
            params.put("kwRaw", "%" + keyword.trim() + "%");
        }
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            q.append(" and model.status = :status");
            params.put("status", status.trim().toUpperCase());
        }
        q.append(" order by model.createDate desc");
        List<ServiceTicket> list = ticketDAO.findAll(q.toString(), params, paging);
        if (list != null) {
            for (ServiceTicket t : list) {
                Hibernate.initialize(t.getProduct());
                Hibernate.initialize(t.getUser());
            }
        }
        return list != null ? list : List.of();
    }

    @Transactional(readOnly = true)
    public ServiceTicket findById(int id) {
        ServiceTicket t = ticketDAO.findById(ServiceTicket.class, id);
        if (t == null || !Integer.valueOf(1).equals(t.getActiveFlag())) {
            return null;
        }
        Hibernate.initialize(t.getProduct());
        Hibernate.initialize(t.getUser());
        return t;
    }

    public ServiceTicket updateByAdmin(int id, String status, String adminResponse, String handledBy) {
        ServiceTicket ticket = ticketDAO.findById(ServiceTicket.class, id);
        if (ticket == null || !Integer.valueOf(1).equals(ticket.getActiveFlag())) {
            throw new IllegalArgumentException("Không tìm thấy phiếu dịch vụ.");
        }
        String normalizedStatus = Set.of(
                constant.TICKET_OPEN,
                constant.TICKET_IN_PROGRESS,
                constant.TICKET_RESOLVED,
                constant.TICKET_REJECTED
        ).contains(status != null ? status.toUpperCase() : "")
                ? status.toUpperCase()
                : ticket.getStatus();

        ticket.setStatus(normalizedStatus);
        ticket.setAdminResponse(adminResponse != null ? adminResponse.trim() : "");
        ticket.setHandledBy(handledBy != null ? handledBy : "admin");
        ticket.setUpdateDate(Instant.now());
        ticketDAO.update(ticket);

        Hibernate.initialize(ticket.getProduct());
        Hibernate.initialize(ticket.getUser());
        log.info("Updated service ticket code={} status={} by={}", ticket.getTicketCode(), normalizedStatus, handledBy);
        return ticket;
    }

    private String generateUniqueTicketCode() {
        String datePart = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        for (int i = 0; i < 10; i++) {
            int rand = 100 + new Random().nextInt(900);
            String code = "BH-" + datePart + "-" + rand;
            if (ticketDAO.findByTicketCode(code) == null) {
                return code;
            }
        }
        return "BH-" + datePart + "-" + (System.currentTimeMillis() % 10000);
    }

    private String normalizeDigits(String phone) {
        return phone == null ? "" : phone.replaceAll("[^0-9]", "");
    }
}
