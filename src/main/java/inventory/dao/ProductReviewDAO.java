package inventory.dao;

import inventory.dao.entity.ProductReview;

import java.util.List;

public interface ProductReviewDAO extends baseDAO<ProductReview> {
    List<ProductReview> findByProductId(int productId);
    List<ProductReview> findByProductAndUser(int productId, int userId);
}
