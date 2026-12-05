package inventory.dao;

import inventory.dao.entity.ProductReview;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
@Transactional
public class ProductReviewDAOImpl extends BaseDAOimpl<ProductReview> implements ProductReviewDAO {

    @Override
    public List<ProductReview> findByProductId(int productId) {
        String hql = "select r from " + ProductReview.class.getName() + " as r "
                + "join fetch r.user "
                + "where r.product.id = :productId and r.activeFlag = 1 "
                + "order by r.createDate desc";
        return getSession().createQuery(hql, ProductReview.class)
                .setParameter("productId", productId)
                .list();
    }

    @Override
    public List<ProductReview> findByProductAndUser(int productId, int userId) {
        String hql = "from " + ProductReview.class.getName() + " as r "
                + "where r.product.id = :productId and r.user.id = :userId and r.activeFlag = 1";
        return getSession().createQuery(hql, ProductReview.class)
                .setParameter("productId", productId)
                .setParameter("userId", userId)
                .list();
    }
}
