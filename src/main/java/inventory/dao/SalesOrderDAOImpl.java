package inventory.dao;

import inventory.dao.entity.SalesOrder;
import inventory.dao.entity.SalesOrderItem;
import inventory.utils.constant;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
@Transactional
public class SalesOrderDAOImpl extends BaseDAOimpl<SalesOrder> implements SalesOrderDAO {

    @Override
    public SalesOrder findByOrderCode(String orderCode) {
        if (orderCode == null || orderCode.isBlank()) {
            return null;
        }
        String hql = "from " + SalesOrder.class.getName()
                + " as model where upper(model.orderCode) = :code and model.activeFlag = 1";
        List<SalesOrder> list = getSession().createQuery(hql, SalesOrder.class)
                .setParameter("code", orderCode.trim().toUpperCase())
                .setMaxResults(1)
                .list();
        return list.isEmpty() ? null : list.get(0);
    }

    @Override
    public boolean hasCustomerPurchasedProduct(int userId, int productId) {
        String hql = "select count(item.id) from " + SalesOrderItem.class.getName() + " as item "
                + "where item.order.customer.id = :userId "
                + "and item.product.id = :productId "
                + "and item.order.activeFlag = 1 "
                + "and item.order.status in (:statuses)";
        Long count = getSession().createQuery(hql, Long.class)
                .setParameter("userId", userId)
                .setParameter("productId", productId)
                .setParameterList("statuses", List.of(
                        constant.ORDER_APPROVED,
                        constant.ORDER_SHIPPING,
                        constant.ORDER_COMPLETED
                ))
                .uniqueResult();
        return count != null && count > 0;
    }

    @Override
    public boolean hasCustomerUsedVoucher(Integer userId, String receiverPhone, String voucherCode) {
        if (voucherCode == null || voucherCode.isBlank()) {
            return false;
        }
        String cleanCode = voucherCode.trim().toUpperCase();
        String phoneDigits = receiverPhone != null ? receiverPhone.replaceAll("[^0-9]", "") : "";
        if ((userId == null || userId <= 0) && phoneDigits.isEmpty()) {
            return false;
        }
        String hql = "from " + SalesOrder.class.getName() + " as o "
                + "where o.activeFlag = 1 "
                + "and o.status <> :cancelled "
                + "and upper(o.voucherCode) = :code";
        List<SalesOrder> matches = getSession().createQuery(hql, SalesOrder.class)
                .setParameter("cancelled", constant.ORDER_CANCELLED)
                .setParameter("code", cleanCode)
                .list();
        if (matches == null || matches.isEmpty()) {
            return false;
        }
        for (SalesOrder o : matches) {
            if (userId != null && userId > 0 && o.getCustomer() != null && userId.equals(o.getCustomer().getId())) {
                return true;
            }
            if (!phoneDigits.isEmpty() && o.getReceiverPhone() != null) {
                String existingDigits = o.getReceiverPhone().replaceAll("[^0-9]", "");
                if (!existingDigits.isEmpty() && existingDigits.equals(phoneDigits)) {
                    return true;
                }
            }
        }
        return false;
    }
}
