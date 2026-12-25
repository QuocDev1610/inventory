package inventory.dao;

import inventory.dao.entity.ProductInfo;
import org.springframework.stereotype.Component;


public interface productInfoDA0 extends baseDAO<ProductInfo>{
    void lockForSale(ProductInfo product);
}
