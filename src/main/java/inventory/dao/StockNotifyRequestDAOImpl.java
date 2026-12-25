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

    private static final String AVAILABLE = "exists (select s.id from ProductInStock s "
            + "where s.product.id = r.productId and s.product.activeFlag = 1 and s.activeFlag = 1 and s.qty > 0)";

    @Override
    @Transactional(readOnly = true)
    public List<StockNotifyRequest> findReady(Integer userId, int limit) {
        String filter = userId == null ? "r.status = 'WAITING'" : "r.userId = :userId and r.status = 'WAITING'";
        String hql = "from StockNotifyRequest r where " + filter + " and " + AVAILABLE + " order by r.createDate";
        var query = getSession().createQuery(hql, StockNotifyRequest.class);
        if (userId != null) query.setParameter("userId", userId);
        return query.setMaxResults(limit).list();
    }

    @Override
    public boolean markContacted(int id) {
        return getSession().createQuery("update StockNotifyRequest r set r.status = 'CONTACTED' "
                + "where r.id = :id and r.status = 'WAITING' and " + AVAILABLE)
                .setParameter("id", id).executeUpdate() == 1;
    }
}
