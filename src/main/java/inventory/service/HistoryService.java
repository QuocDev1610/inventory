package inventory.service;

import inventory.dao.HistoryDAO;
import inventory.dao.entity.History;
import inventory.dao.entity.Invoice;
import inventory.dao.entity.ProductInfo;
import inventory.model.paging;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Transactional
@Service
public class HistoryService {
    private final HistoryDAO historyDAO;

    public HistoryService(HistoryDAO historyDAO) {
        this.historyDAO = historyDAO;
    }

    @Transactional(readOnly = true)
    public List<History> findAll(History searchForm, paging paging) {
        StringBuilder query = new StringBuilder();
        Map<String, Object> params = new HashMap<>();

        if (searchForm != null) {
            // Đưa actionName và type ra NGOÀI khối if (product != null)
            if (searchForm.getActionName() != null && !searchForm.getActionName().isBlank()) {
                query.append(" and model.actionName like :actionName");
                params.put("actionName", "%" + searchForm.getActionName().trim() + "%");
            }
            if (searchForm.getType() != null && searchForm.getType() != 0) {
                query.append(" and model.type = :type");
                params.put("type", searchForm.getType());
            }

            ProductInfo product = searchForm.getProduct();
            if (product != null) {
                if (product.getCate() != null && product.getCate().getName() != null && !product.getCate().getName().isBlank()) {
                    query.append(" and model.product.cate.name like :namecate");
                    params.put("namecate", "%" + product.getCate().getName().trim() + "%");
                }
                if (product.getCode() != null && !product.getCode().isBlank()) {
                    query.append(" and model.product.code like :code");
                    params.put("code", "%" + product.getCode().trim() + "%");
                }
                if (product.getName() != null && !product.getName().isBlank()) {
                    // ĐÃ SỬA: dùng product.getName() thay vì searchForm.getActionName()
                    query.append(" and model.product.name like :name");
                    params.put("name", "%" + product.getName().trim() + "%");
                }
            }
        }
        query.append(" order by model.updateDate desc");
        return historyDAO.findAll(query.toString(), params, paging);
    }

    public void Save(Invoice invoice, String actionName) {
        Instant now = Instant.now();
        History history = new History();
        history.setProduct(invoice.getProduct());
        history.setActionName(actionName);
        history.setActiveFlag(1);
        history.setQty(invoice.getQty());
        history.setPrice(invoice.getPrice());
        history.setType(invoice.getType());
        history.setCreateDate(now);
        history.setUpdateDate(now);
        historyDAO.save(history);
    }
}