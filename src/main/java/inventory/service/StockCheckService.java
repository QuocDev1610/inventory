package inventory.service;

import inventory.dao.HistoryDAO;
import inventory.dao.ProductinStockDAO;
import inventory.dao.StockCheckDAO;
import inventory.dao.entity.History;
import inventory.dao.entity.ProductInStock;
import inventory.dao.entity.ProductInfo;
import inventory.dao.entity.StockCheck;
import inventory.dao.entity.User;
import inventory.dao.productInfoDA0;
import inventory.model.paging;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional
public class StockCheckService {
    private static final Logger log = LoggerFactory.getLogger(StockCheckService.class);

    private final StockCheckDAO stockCheckDAO;
    private final ProductinStockDAO productInStockDAO;
    private final ProductinStockService productInStockService;
    private final productInfoDA0 productInfoDAO;
    private final HistoryDAO historyDAO;

    public StockCheckService(StockCheckDAO stockCheckDAO,
                             ProductinStockDAO productInStockDAO,
                             ProductinStockService productInStockService,
                             productInfoDA0 productInfoDAO,
                             HistoryDAO historyDAO) {
        this.stockCheckDAO = stockCheckDAO;
        this.productInStockDAO = productInStockDAO;
        this.productInStockService = productInStockService;
        this.productInfoDAO = productInfoDAO;
        this.historyDAO = historyDAO;
    }

    @Transactional(readOnly = true)
    public List<StockCheck> findAll(StockCheck filter, paging paging) {
        StringBuilder query = new StringBuilder();
        Map<String, Object> params = new HashMap<>();

        if (filter != null) {
            if (filter.getCode() != null && !filter.getCode().isBlank()) {
                query.append(" and model.code like :code");
                params.put("code", "%" + filter.getCode().trim() + "%");
            }
            if (filter.getReason() != null && !filter.getReason().isBlank()) {
                query.append(" and model.reason like :reason");
                params.put("reason", "%" + filter.getReason().trim() + "%");
            }
            if (filter.getProduct() != null && filter.getProduct().getName() != null
                    && !filter.getProduct().getName().isBlank()) {
                query.append(" and model.product.name like :productName");
                params.put("productName", "%" + filter.getProduct().getName().trim() + "%");
            }
        }
        query.append(" order by model.checkDate desc");
        return stockCheckDAO.findAll(query.toString(), params, paging);
    }

    @Transactional(readOnly = true)
    public StockCheck findById(int id) {
        StockCheck sc = stockCheckDAO.findById(StockCheck.class, id);
        return (sc != null && Integer.valueOf(1).equals(sc.getActiveFlag())) ? sc : null;
    }

    @Transactional(readOnly = true)
    public int getCurrentStockQty(int productId) {
        List<ProductInStock> list = productInStockDAO.findByProperty("product.id", productId);
        if (list == null || list.isEmpty() || list.get(0).getQty() == null) {
            return 0;
        }
        return list.get(0).getQty();
    }

    @Transactional(readOnly = true)
    public BigDecimal getCurrentStockPrice(int productId) {
        List<ProductInStock> list = productInStockDAO.findByProperty("product.id", productId);
        if (list == null || list.isEmpty() || list.get(0).getPrice() == null) {
            return BigDecimal.ZERO;
        }
        return list.get(0).getPrice();
    }

    public void saveStockCheck(StockCheck form, User currentUser) {
        if (form.getProduct() == null || form.getProduct().getId() == null) {
            throw new IllegalArgumentException("Vui lòng chọn sản phẩm cần kiểm kê.");
        }
        if (form.getActualQty() == null || form.getActualQty() < 0) {
            throw new IllegalArgumentException("Số lượng thực tế không hợp lệ (>= 0).");
        }
        if (form.getCode() == null || form.getCode().isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập mã phiếu kiểm kê.");
        }

        List<StockCheck> duplicate = stockCheckDAO.findByProperty("code", form.getCode().trim());
        if (duplicate != null && !duplicate.isEmpty()) {
            throw new IllegalArgumentException("Mã phiếu kiểm kê '" + form.getCode().trim() + "' đã tồn tại.");
        }

        ProductInfo managedProduct = productInfoDAO.findById(ProductInfo.class, form.getProduct().getId());
        if (managedProduct == null || !Integer.valueOf(1).equals(managedProduct.getActiveFlag())) {
            throw new IllegalArgumentException("Sản phẩm không tồn tại hoặc đã ngừng sử dụng.");
        }

        int systemQty = getCurrentStockQty(managedProduct.getId());
        int actualQty = form.getActualQty();
        int diff = actualQty - systemQty;

        if (diff != 0) {
            productInStockService.adjustStock(managedProduct, diff, null, false);
        }

        Instant now = Instant.now();
        StockCheck entity = new StockCheck();
        entity.setCode(form.getCode().trim());
        entity.setProduct(managedProduct);
        entity.setSystemQty(systemQty);
        entity.setActualQty(actualQty);
        entity.setDifferenceQty(diff);
        entity.setReason(form.getReason() != null ? form.getReason().trim() : "");
        entity.setCheckedBy(currentUser != null ? currentUser.getName() : "Hệ thống");
        entity.setCheckDate(now);
        entity.setActiveFlag(1);
        entity.setCreateDate(now);
        entity.setUpdateDate(now);
        stockCheckDAO.save(entity);

        // Ghi nhật ký kiểm kê vào bảng History để minh bạch truy vết
        History history = new History();
        history.setProduct(managedProduct);
        String diffSign = diff > 0 ? ("+" + diff) : String.valueOf(diff);
        history.setActionName("Kiểm kê (" + diffSign + ")");
        history.setType(diff >= 0 ? 1 : 2);
        history.setQty(Math.abs(diff));
        history.setPrice(getCurrentStockPrice(managedProduct.getId()));
        history.setActiveFlag(1);
        history.setCreateDate(now);
        history.setUpdateDate(now);
        historyDAO.save(history);

        log.info("Recorded stock check code={} productId={} sys={} actual={} diff={}",
                entity.getCode(), managedProduct.getId(), systemQty, actualQty, diff);
    }
}
