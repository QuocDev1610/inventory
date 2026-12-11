package inventory.dao;

import inventory.dao.entity.StockNotifyRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
@Transactional
public class StockNotifyRequestDAOImpl extends BaseDAOimpl<StockNotifyRequest> implements StockNotifyRequestDAO {

    @Override
    public List<StockNotifyRequest> findWaitingByProductAndPhone(int productId, String phone) {
        if (phone == null || phone.isBlank()) {
            return List.of();
        }
        String hql = "from " + StockNotifyRequest.class.getName()
                + " as model where model.productId = :pid and model.phone = :phone and model.status = 'WAITING'";
        return getSession().createQuery(hql, StockNotifyRequest.class)
                .setParameter("pid", productId)
                .setParameter("phone", phone.trim())
                .list();
    }
}
