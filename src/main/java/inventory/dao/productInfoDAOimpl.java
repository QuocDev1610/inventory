package inventory.dao;

import inventory.dao.entity.ProductInfo;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Transactional
@Repository
public class productInfoDAOimpl extends BaseDAOimpl<ProductInfo> implements productInfoDA0 {
    @Override
    public void lockForSale(ProductInfo product) {
        getSession().refresh(product, org.hibernate.LockMode.PESSIMISTIC_WRITE);
    }
}
