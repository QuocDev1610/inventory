package inventory.dao.entity;

import inventory.utils.constant;

import javax.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "sales_order", uniqueConstraints = {
        @UniqueConstraint(name = "uk_sales_order_code", columnNames = "order_code")
})
public class SalesOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Integer id;

    @Column(name = "order_code", nullable = false, length = 50)
    private String orderCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User customer;

    @Column(name = "receiver_name", nullable = false, length = 120)
    private String receiverName;

    @Column(name = "receiver_phone", nullable = false, length = 30)
    private String receiverPhone;

    @Column(name = "shipping_address", nullable = false, length = 300)
    private String shippingAddress;

    @Column(name = "note", length = 500)
    private String note;

    @Column(name = "subtotal", nullable = false, precision = 15, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "discount_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "voucher_code", length = 40)
    private String voucherCode;

    @Column(name = "member_discount_amount", precision = 15, scale = 2)
    private BigDecimal memberDiscountAmount = BigDecimal.ZERO;

    @Column(name = "points_redeemed")
    private Integer pointsRedeemed = 0;

    @Column(name = "payment_method", nullable = false, length = 20)
    private String paymentMethod = constant.PAY_COD;

    @Column(name = "payment_status", nullable = false, length = 25)
    private String paymentStatus = constant.PAY_UNPAID;

    @Column(name = "status", nullable = false, length = 20)
    private String status = constant.ORDER_PENDING;

    @Column(name = "stock_deducted", nullable = false)
    private Boolean stockDeducted = Boolean.FALSE;

    @Column(name = "approved_by", length = 80)
    private String approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    @Column(name = "active_flag", nullable = false)
    private Integer activeFlag = 1;

    @Column(name = "CREATE_DATE", nullable = false)
    private Instant createDate;

    @Column(name = "UPDATE_DATE", nullable = false)
    private Instant updateDate;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SalesOrderItem> items = new ArrayList<>();

    public void addItem(SalesOrderItem item) {
        item.setOrder(this);
        this.items.add(item);
    }

    @Transient
    public int getTotalQty() {
        int sum = 0;
        if (items != null) {
            for (SalesOrderItem it : items) {
                if (it.getQty() != null) sum += it.getQty();
            }
        }
        return sum;
    }

    @Transient
    public String getStatusLabel() {
        if (constant.ORDER_PENDING.equals(status)) return "Chờ duyệt";
        if (constant.ORDER_APPROVED.equals(status)) return "Đã duyệt & xuất kho";
        if (constant.ORDER_SHIPPING.equals(status)) return "Đang giao hàng";
        if (constant.ORDER_COMPLETED.equals(status)) return "Hoàn thành";
        if (constant.ORDER_CANCELLED.equals(status)) return "Đã hủy";
        return status;
    }

    @Transient
    public String getPaymentMethodLabel() {
        if (constant.PAY_VIETQR.equals(paymentMethod)) return "Chuyển khoản VietQR";
        if (constant.PAY_INSTALLMENT.equals(paymentMethod)) return "Trả góp 0% lãi suất";
        return "Thanh toán khi nhận hàng (COD)";
    }

    @Transient
    public String getPaymentStatusLabel() {
        if (constant.PAY_PAID.equals(paymentStatus)) return "Đã thanh toán";
        if (constant.PAY_AWAITING_CONFIRM.equals(paymentStatus)) return "Chờ xác nhận CK";
        return "Chưa thanh toán";
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public String getOrderCode() { return orderCode; }
    public void setOrderCode(String orderCode) { this.orderCode = orderCode; }

    public User getCustomer() { return customer; }
    public void setCustomer(User customer) { this.customer = customer; }

    public String getReceiverName() { return receiverName; }
    public void setReceiverName(String receiverName) { this.receiverName = receiverName; }

    public String getReceiverPhone() { return receiverPhone; }
    public void setReceiverPhone(String receiverPhone) { this.receiverPhone = receiverPhone; }

    public String getShippingAddress() { return shippingAddress; }
    public void setShippingAddress(String shippingAddress) { this.shippingAddress = shippingAddress; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }

    public BigDecimal getDiscountAmount() { return discountAmount; }
    public void setDiscountAmount(BigDecimal discountAmount) { this.discountAmount = discountAmount; }

    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }

    public String getVoucherCode() { return voucherCode; }
    public void setVoucherCode(String voucherCode) { this.voucherCode = voucherCode; }

    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }

    public String getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(String paymentStatus) { this.paymentStatus = paymentStatus; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Boolean getStockDeducted() { return stockDeducted; }
    public void setStockDeducted(Boolean stockDeducted) { this.stockDeducted = stockDeducted; }

    public String getApprovedBy() { return approvedBy; }
    public void setApprovedBy(String approvedBy) { this.approvedBy = approvedBy; }

    public Instant getApprovedAt() { return approvedAt; }
    public void setApprovedAt(Instant approvedAt) { this.approvedAt = approvedAt; }

    public String getCancelReason() { return cancelReason; }
    public void setCancelReason(String cancelReason) { this.cancelReason = cancelReason; }

    public Integer getActiveFlag() { return activeFlag; }
    public void setActiveFlag(Integer activeFlag) { this.activeFlag = activeFlag; }

    public Instant getCreateDate() { return createDate; }
    public void setCreateDate(Instant createDate) { this.createDate = createDate; }

    public Instant getUpdateDate() { return updateDate; }
    public void setUpdateDate(Instant updateDate) { this.updateDate = updateDate; }

    public List<SalesOrderItem> getItems() { return items; }
    public void setItems(List<SalesOrderItem> items) { this.items = items; }

    public BigDecimal getMemberDiscountAmount() { return memberDiscountAmount; }
    public void setMemberDiscountAmount(BigDecimal memberDiscountAmount) { this.memberDiscountAmount = memberDiscountAmount; }

    @Transient
    public BigDecimal getEffectiveMemberDiscountAmount() {
        return memberDiscountAmount != null ? memberDiscountAmount : BigDecimal.ZERO;
    }

    public Integer getPointsRedeemed() { return pointsRedeemed; }
    public void setPointsRedeemed(Integer pointsRedeemed) { this.pointsRedeemed = pointsRedeemed; }

    @Transient
    public int getEffectivePointsRedeemed() {
        return pointsRedeemed != null && pointsRedeemed > 0 ? pointsRedeemed : 0;
    }
}
