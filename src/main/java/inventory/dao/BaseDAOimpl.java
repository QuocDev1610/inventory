package inventory.dao;

import inventory.model.paging;
import org.hibernate.Session;
import org.hibernate.query.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import java.lang.reflect.ParameterizedType;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Transactional
@Repository
public abstract class BaseDAOimpl<E> implements baseDAO<E> {

    // Chỉ cho phép tên thuộc tính hợp lệ (chữ, số, gạch dưới, dấu chấm như "product.id") -> chống HQL Injection
    private static final Pattern SAFE_PROPERTY_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_.]*$");

    @PersistenceContext
    private EntityManager entityManager;

    private final Class<E> persistentClass;

    @SuppressWarnings("unchecked")
    public BaseDAOimpl() {
        this.persistentClass = (Class<E>) ((ParameterizedType) getClass()
                .getGenericSuperclass()).getActualTypeArguments()[0];
    }

    protected Session getSession() {
        return entityManager.unwrap(Session.class);
    }

    @Override
    public List<E> findAll(String query, Map<String, Object> params, paging paging) {
        return executeFindAll(query, params, paging, true);
    }

    @Override
    public List<E> findAllIncludingInactive(String query, Map<String, Object> params, paging paging) {
        return executeFindAll(query, params, paging, false);
    }

    private List<E> executeFindAll(String query, Map<String, Object> params, paging paging, boolean onlyActive) {
        String baseWhere = onlyActive ? " where model.activeFlag = 1 " : " where 1=1 ";

        StringBuilder hql = new StringBuilder("from ")
                .append(persistentClass.getName())
                .append(" as model ")
                .append(baseWhere);
        if (query != null && !query.isBlank()) {
            hql.append(query);
        }

        Query<E> queryObj = getSession().createQuery(hql.toString(), persistentClass);
        bindParameters(queryObj, params);

        // Chỉ chạy câu SELECT COUNT khi thực sự cần phân trang
        if (paging != null) {
            String filterWithoutOrder = stripOrderBy(query);
            StringBuilder countHql = new StringBuilder("select count(model.id) from ")
                    .append(persistentClass.getName())
                    .append(" as model ")
                    .append(baseWhere);
            if (!filterWithoutOrder.isBlank()) {
                countHql.append(filterWithoutOrder);
            }

            Query<Long> queryCount = getSession().createQuery(countHql.toString(), Long.class);
            bindParameters(queryCount, params);
            Long total = queryCount.uniqueResult();
            paging.setTotalRows(total != null ? total : 0L);

            queryObj.setFirstResult(paging.getOffset());
            queryObj.setMaxResults(paging.getRecordPerPage());
        }

        return queryObj.list();
    }

    private void bindParameters(Query<?> query, Map<String, Object> params) {
        if (params != null && !params.isEmpty()) {
            for (Map.Entry<String, Object> entry : params.entrySet()) {
                query.setParameter(entry.getKey(), entry.getValue());
            }
        }
    }

    private String stripOrderBy(String query) {
        if (query == null || query.isBlank()) {
            return "";
        }
        int idx = query.toLowerCase().indexOf(" order by ");
        return (idx >= 0) ? query.substring(0, idx) : query;
    }

    @Override
    public E findById(Class<E> e, int id) {
        return getSession().get(persistentClass, id);
    }

    @Override
    public List<E> findByProperty(String name, Object value) {
        if (name == null || !SAFE_PROPERTY_PATTERN.matcher(name).matches()) {
            throw new IllegalArgumentException("Tên thuộc tính truy vấn không hợp lệ: " + name);
        }
        String hql = "from " + persistentClass.getName()
                + " as model where model." + name + " = :value and model.activeFlag = 1";
        return getSession().createQuery(hql, persistentClass)
                .setParameter("value", value)
                .list();
    }

    @Override
    public void save(E e) {
        getSession().save(e);
    }

    @Override
    public void update(E e) {
        getSession().merge(e);
    }
}