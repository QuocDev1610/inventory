package inventory.dao;

import inventory.dao.entity.UserCartItem;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
@Transactional
public class UserCartItemDAOImpl extends BaseDAOimpl<UserCartItem> implements UserCartItemDAO {

    @Override
    public List<UserCartItem> findByUserId(Integer userId) {
        if (userId == null) {
            return List.of();
        }
        String hql = "from " + UserCartItem.class.getName() + " as model where model.userId = :uid order by model.id asc";
        return getSession().createQuery(hql, UserCartItem.class)
                .setParameter("uid", userId)
                .list();
    }

    @Override
    public void deleteByUserId(Integer userId) {
        if (userId == null) {
            return;
        }
        String hql = "delete from " + UserCartItem.class.getName() + " where userId = :uid";
        getSession().createQuery(hql)
                .setParameter("uid", userId)
                .executeUpdate();
    }
}
