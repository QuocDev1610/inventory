package inventory.dao.entity;

import javax.persistence.*;
import java.time.Instant;

/**
 * Lưu trữ bền vững giỏ hàng theo tài khoản người dùng (user_id) trong DB
 * để khách hàng đăng xuất rồi đăng nhập lại (hoặc đổi thiết bị) vẫn giữ nguyên giỏ hàng & mã giảm giá.
 */
@Entity
@Table(name = "user_cart_item", indexes = {
        @Index(name = "idx_user_cart_user", columnList = "user_id")
})
public class UserCartItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Integer id;

    @Column(name = "user_id", nullable = false)
    private Integer userId;

    @Column(name = "product_id", nullable = false)
    private Integer productId;

    @Column(name = "qty", nullable = false)
    private Integer qty = 1;

    @Column(name = "selected_storage", length = 60)
    private String selectedStorage = "";

    @Column(name = "selected_color", length = 80)
    private String selectedColor = "";

    @Column(name = "applied_voucher_code", length = 40)
    private String appliedVoucherCode = "";

    @Column(name = "update_date", nullable = false)
    private Instant updateDate;

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public Integer getUserId() { return userId; }
    public void setUserId(Integer userId) { this.userId = userId; }

    public Integer getProductId() { return productId; }
    public void setProductId(Integer productId) { this.productId = productId; }

    public Integer getQty() { return qty; }
    public void setQty(Integer qty) { this.qty = qty; }

    public String getSelectedStorage() { return selectedStorage; }
    public void setSelectedStorage(String selectedStorage) { this.selectedStorage = selectedStorage != null ? selectedStorage : ""; }

    public String getSelectedColor() { return selectedColor; }
    public void setSelectedColor(String selectedColor) { this.selectedColor = selectedColor != null ? selectedColor : ""; }

    public String getAppliedVoucherCode() { return appliedVoucherCode; }
    public void setAppliedVoucherCode(String appliedVoucherCode) { this.appliedVoucherCode = appliedVoucherCode != null ? appliedVoucherCode : ""; }

    public Instant getUpdateDate() { return updateDate; }
    public void setUpdateDate(Instant updateDate) { this.updateDate = updateDate; }
}
