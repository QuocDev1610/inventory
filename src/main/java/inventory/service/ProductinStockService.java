package inventory.service;

import inventory.dao.ProductinStockDAO;
import inventory.dao.entity.ProductInStock;
import inventory.dao.entity.ProductInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class ProductinStockService {
    private static final Logger log = LoggerFactory.getLogger(ProductinStockService.class);
    private final ProductinStockDAO productInStockDAO;
    private ShopCatalogService catalogService;

    public ProductinStockService(ProductinStockDAO productInStockDAO) {
        this.productInStockDAO = productInStockDAO;
    }

    @Autowired(required = false)
    public void setCatalogService(ShopCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    private void evictCatalogCache() {
        if (catalogService != null) {
            catalogService.evictCache();
        }
    }

    /**
     * Điều chỉnh tồn kho theo độ lệch deltaQty (+ tăng, - giảm).
     * Ném IllegalStateException nếu tồn kho không đủ -> Spring tự rollback toàn bộ transaction.
     */
    public void adjustStock(ProductInfo product, int deltaQty, BigDecimal latestPrice, boolean updatePrice) {
        if (product == null || product.getId() == null) {
            throw new IllegalArgumentException("Sản phẩm không hợp lệ.");
        }

        List<ProductInStock> list = productInStockDAO.findByProperty("product.id", product.getId());
        Instant now = Instant.now();

        if (list != null && !list.isEmpty()) {
            ProductInStock stock = list.get(0);
            int currentQty = (stock.getQty() != null) ? stock.getQty() : 0;
            int newQty = currentQty + deltaQty;

            if (newQty < 0) {
                throw new IllegalStateException(
                        "Số lượng tồn kho không đủ! Hiện còn: " + currentQty + ", cần trừ: " + Math.abs(deltaQty));
            }

            stock.setQty(newQty);
            if (updatePrice && latestPrice != null) {
                stock.setPrice(latestPrice);
            }
            stock.setUpdateDate(now);
            productInStockDAO.update(stock);
            evictCatalogCache();
            log.info("Updated stock productId={} delta={} newQty={}", product.getId(), deltaQty, newQty);
        } else {
            if (deltaQty < 0) {
                throw new IllegalStateException("Sản phẩm chưa có hàng trong kho để xuất!");
            }
            ProductInStock stock = new ProductInStock();
            stock.setProduct(product);
            stock.setQty(deltaQty);
            stock.setPrice(latestPrice != null ? latestPrice : BigDecimal.ZERO);
            stock.setActiveFlag(1);
            stock.setCreateDate(now);
            stock.setUpdateDate(now);
            productInStockDAO.save(stock);
            evictCatalogCache();
            log.info("Inserted stock productId={} qty={}", product.getId(), deltaQty);
        }
    }
}
