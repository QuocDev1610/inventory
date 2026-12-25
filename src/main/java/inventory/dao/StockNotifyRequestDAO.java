package inventory.dao;

import inventory.dao.entity.StockNotifyRequest;

import java.util.List;

public interface StockNotifyRequestDAO extends baseDAO<StockNotifyRequest> {
    List<StockNotifyRequest> findReady(Integer userId, int limit);
    boolean markContacted(int id);
    List<StockNotifyRequest> findWaitingByProductAndPhone(int productId, String phone);
}
