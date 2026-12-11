package inventory.service;

import inventory.dao.UserCartItemDAO;
import inventory.dao.entity.UserCartItem;
import inventory.model.ShopCartItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Quản lý lưu & khôi phục giỏ hàng theo tài khoản trong cơ sở dữ liệu.
 * Đảm bảo khách đăng xuất / đăng nhập lại không bị mất sản phẩm hay mã giảm giá đã chọn.
 */
@Service
public class UserCartService {
    private static final Logger log = LoggerFactory.getLogger(UserCartService.class);

    private final UserCartItemDAO userCartItemDAO;

    public UserCartService(UserCartItemDAO userCartItemDAO) {
        this.userCartItemDAO = userCartItemDAO;
    }

    public static class SavedCartSnapshot {
        private final List<UserCartItem> items;
        private final String appliedVoucherCode;

        public SavedCartSnapshot(List<UserCartItem> items, String appliedVoucherCode) {
            this.items = items != null ? items : List.of();
            this.appliedVoucherCode = appliedVoucherCode != null ? appliedVoucherCode : "";
        }

        public List<UserCartItem> getItems() { return items; }
        public String getAppliedVoucherCode() { return appliedVoucherCode; }
    }

    @Transactional(readOnly = true)
    public SavedCartSnapshot loadUserCart(Integer userId) {
        if (userId == null) {
            return new SavedCartSnapshot(List.of(), "");
        }
        try {
            List<UserCartItem> rows = userCartItemDAO.findByUserId(userId);
            if (rows == null || rows.isEmpty()) {
                return new SavedCartSnapshot(List.of(), "");
            }
            String voucher = "";
            for (UserCartItem r : rows) {
                if (r.getAppliedVoucherCode() != null && !r.getAppliedVoucherCode().isBlank()) {
                    voucher = r.getAppliedVoucherCode().trim().toUpperCase();
                    break;
                }
            }
            return new SavedCartSnapshot(new ArrayList<>(rows), voucher);
        } catch (Exception ex) {
            log.warn("Could not load persistent cart for userId={}: {}", userId, ex.getMessage());
            return new SavedCartSnapshot(List.of(), "");
        }
    }

    @Transactional
    public void saveUserCart(Integer userId, Collection<ShopCartItem> items, String appliedVoucherCode) {
        if (userId == null) {
            return;
        }
        try {
            userCartItemDAO.deleteByUserId(userId);
            if (items == null || items.isEmpty()) {
                return;
            }
            Instant now = Instant.now();
            String voucher = appliedVoucherCode != null ? appliedVoucherCode.trim().toUpperCase() : "";
            for (ShopCartItem ci : items) {
                if (ci == null || ci.getProductId() == null || ci.getQty() <= 0) {
                    continue;
                }
                UserCartItem row = new UserCartItem();
                row.setUserId(userId);
                row.setProductId(ci.getProductId());
                row.setQty(ci.getQty());
                row.setSelectedStorage(ci.getSelectedStorage());
                row.setSelectedColor(ci.getSelectedColor());
                row.setAppliedVoucherCode(voucher);
                row.setUpdateDate(now);
                userCartItemDAO.save(row);
            }
        } catch (Exception ex) {
            log.warn("Could not save persistent cart for userId={}: {}", userId, ex.getMessage());
        }
    }

    @Transactional
    public void clearUserCart(Integer userId) {
        if (userId == null) {
            return;
        }
        try {
            userCartItemDAO.deleteByUserId(userId);
        } catch (Exception ex) {
            log.warn("Could not clear persistent cart for userId={}: {}", userId, ex.getMessage());
        }
    }
}
