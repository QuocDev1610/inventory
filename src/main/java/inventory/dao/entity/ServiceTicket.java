package inventory.dao.entity;

import inventory.utils.constant;

import javax.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "service_ticket", uniqueConstraints = {
        @UniqueConstraint(name = "uk_service_ticket_code", columnNames = "ticket_code")
})
public class ServiceTicket {
    public static final String TYPE_WARRANTY = "WARRANTY";
    public static final String TYPE_REPAIR = "REPAIR";
    public static final String TYPE_CONSULT = "CONSULT";
    public static final String TYPE_RETURN = "RETURN";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Integer id;

    @Column(name = "ticket_code", nullable = false, length = 50)
    private String ticketCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private ProductInfo product;

    @Column(name = "order_code", length = 50)
    private String orderCode;

    @Column(name = "service_type", nullable = false, length = 25)
    private String serviceType = TYPE_WARRANTY;

    @Column(name = "customer_name", nullable = false, length = 120)
    private String customerName;

    @Column(name = "customer_phone", nullable = false, length = 30)
    private String customerPhone;

    @Column(name = "serial_number", length = 80)
    private String serialNumber;

    @Lob
    @Column(name = "issue_description", nullable = false)
    private String issueDescription;

    @Lob
    @Column(name = "admin_response")
    private String adminResponse;

    @Column(name = "handled_by", length = 80)
    private String handledBy;

    @Column(name = "status", nullable = false, length = 20)
    private String status = constant.TICKET_OPEN;

    @Column(name = "active_flag", nullable = false)
    private Integer activeFlag = 1;

    @Column(name = "CREATE_DATE", nullable = false)
    private Instant createDate;

    @Column(name = "UPDATE_DATE", nullable = false)
    private Instant updateDate;

    @Transient
    public String getServiceTypeLabel() {
        if (TYPE_WARRANTY.equals(serviceType)) return "Bảo hành chính hãng";
        if (TYPE_REPAIR.equals(serviceType)) return "Sửa chữa kỹ thuật";
        if (TYPE_RETURN.equals(serviceType)) return "Đổi trả sản phẩm";
        if (TYPE_CONSULT.equals(serviceType)) return "Tư vấn & Hỗ trợ";
        return serviceType;
    }

    @Transient
    public String getStatusLabel() {
        if (constant.TICKET_OPEN.equals(status)) return "Mới tiếp nhận";
        if (constant.TICKET_IN_PROGRESS.equals(status)) return "Đang xử lý";
        if (constant.TICKET_RESOLVED.equals(status)) return "Đã hoàn tất";
        if (constant.TICKET_REJECTED.equals(status)) return "Từ chối";
        return status;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public String getTicketCode() { return ticketCode; }
    public void setTicketCode(String ticketCode) { this.ticketCode = ticketCode; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public ProductInfo getProduct() { return product; }
    public void setProduct(ProductInfo product) { this.product = product; }

    public String getOrderCode() { return orderCode; }
    public void setOrderCode(String orderCode) { this.orderCode = orderCode; }

    public String getServiceType() { return serviceType; }
    public void setServiceType(String serviceType) { this.serviceType = serviceType; }

    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }

    public String getCustomerPhone() { return customerPhone; }
    public void setCustomerPhone(String customerPhone) { this.customerPhone = customerPhone; }

    public String getSerialNumber() { return serialNumber; }
    public void setSerialNumber(String serialNumber) { this.serialNumber = serialNumber; }

    public String getIssueDescription() { return issueDescription; }
    public void setIssueDescription(String issueDescription) { this.issueDescription = issueDescription; }

    public String getAdminResponse() { return adminResponse; }
    public void setAdminResponse(String adminResponse) { this.adminResponse = adminResponse; }

    public String getHandledBy() { return handledBy; }
    public void setHandledBy(String handledBy) { this.handledBy = handledBy; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Integer getActiveFlag() { return activeFlag; }
    public void setActiveFlag(Integer activeFlag) { this.activeFlag = activeFlag; }

    public Instant getCreateDate() { return createDate; }
    public void setCreateDate(Instant createDate) { this.createDate = createDate; }

    public Instant getUpdateDate() { return updateDate; }
    public void setUpdateDate(Instant updateDate) { this.updateDate = updateDate; }
}
