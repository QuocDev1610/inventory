package inventory.service;

import inventory.dao.entity.ProductInStock;
import inventory.dao.entity.ProductInfo;
import inventory.model.paging;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.persistence.EntityManager;
import javax.persistence.Tuple;
import javax.persistence.TypedQuery;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Shared search for the product and inventory screens. */
@Service
@Transactional(readOnly = true)
public class AdminCatalogService {
    private final EntityManager entityManager;

    public AdminCatalogService(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public Page<ProductInfo> products(ProductInfo filter, Integer categoryId, int page) {
        Filter where = new Filter("ProductInfo p", "p", "");
        if (filter.getId() != null && filter.getId() != 0) {
            where.equal("p.id", "id", filter.getId());
        }
        where.contains("p.description", "description", filter.getDescription());
        return search(ProductInfo.class, where, filter, categoryId, page);
    }

    public Page<ProductInStock> stock(ProductInStock filter, Integer categoryId, int page) {
        Filter where = new Filter("ProductInStock s", "s", "s.product p");
        ProductInfo product = filter.getProduct();
        if (product != null && product.getCate() != null) {
            where.contains("c.name", "category", product.getCate().getName());
        }
        return search(ProductInStock.class, where, product, categoryId, page);
    }

    private <T> Page<T> search(Class<T> type, Filter where, ProductInfo product, Integer categoryId, int number) {
        if (product != null) {
            where.contains("p.code", "code", product.getCode());
            where.contains("p.name", "name", product.getName());
        }

        // Count all matching categories before narrowing the page to one category.
        String totals = "select c.id as categoryId, c.name as label, count(p.id) as quantity from "
                + where.from(false) + where.conditions
                + " group by c.id, c.name order by c.id";
        TypedQuery<Tuple> counts = entityManager.createQuery(totals, Tuple.class);
        where.params.forEach(counts::setParameter);
        List<Tuple> categories = counts.getResultList();
        long all = 0;
        long selected = 0;
        for (Tuple category : categories) {
            long count = category.get("quantity", Long.class);
            all += count;
            if (Objects.equals(categoryId, category.get("categoryId"))) selected = count;
        }
        paging pagination = new paging(10);
        pagination.setCurrentPage(number);
        pagination.setTotalRows(categoryId == null ? all : selected);
        if (categoryId != null) where.equal("c.id", "categoryId", categoryId);

        String rows = "select " + where.root + " from " + where.from(true) + where.conditions + " order by " + where.root + ".id";
        TypedQuery<T> query = entityManager.createQuery(rows, type);
        where.params.forEach(query::setParameter);
        List<T> items = query.setFirstResult(pagination.getOffset())
                .setMaxResults(pagination.getRecordPerPage()).getResultList();
        return new Page<>(items, pagination, categories, all, categoryId);
    }

    private static class Filter {
        final String source;
        final String root;
        final String productJoin;
        final Map<String, Object> params = new LinkedHashMap<>();
        String conditions;

        Filter(String source, String root, String productJoin) {
            this.productJoin = productJoin;
            this.source = source;
            this.root = root;
            this.conditions = " where " + root + ".activeFlag = 1";
        }

        String from(boolean fetch) {
            String join = fetch ? " join fetch " : " join ";
            return source + (productJoin.isEmpty() ? "" : join + productJoin) + join + "p.cate c";
        }

        void equal(String field, String key, Integer id) {
            conditions += " and " + field + " = :" + key;
            params.put(key, id);
        }

        void contains(String field, String key, String value) {
            if (value == null || value.isBlank()) return;
            conditions += " and " + field + " like :" + key;
            params.put(key, "%" + value.trim() + "%");
        }
    }

    public static final class Page<T> {
        public final List<T> items;
        public final paging pagination;
        public final List<Tuple> categories;
        public final long total;
        public final Integer categoryId;

        private Page(List<T> items, paging pagination, List<Tuple> categories, long total, Integer categoryId) {
            this.items = items;
            this.pagination = pagination;
            this.categories = categories;
            this.total = total;
            this.categoryId = categoryId;
        }
    }
}
