package inventory.dao;

import inventory.dao.entity.SalesOrder;

public interface SalesOrderDAO extends baseDAO<SalesOrder> {
    SalesOrder findByOrderCode(String orderCode);
    boolean hasCustomerPurchasedProduct(int userId, int productId);
    boolean hasCustomerUsedVoucher(Integer userId, String receiverPhone, String voucherCode);
}
