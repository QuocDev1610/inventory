package inventory.dao;

import inventory.dao.entity.StockNotifyRequest;

import java.util.List;

public interface StockNotifyRequestDAO extends baseDAO<StockNotifyRequest> {
    List<StockNotifyRequest> findWaitingByProductAndPhone(int productId, String phone);
}
