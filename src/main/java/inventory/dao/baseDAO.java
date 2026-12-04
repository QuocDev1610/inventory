package inventory.dao;

import inventory.model.paging;
import java.util.List;
import java.util.Map;

public interface baseDAO<E> {
    List<E> findAll(String query, Map<String, Object> params, paging paging);
    List<E> findAllIncludingInactive(String query, Map<String, Object> params, paging paging);
    E findById(Class<E> e, int id);
    List<E> findByProperty(String name, Object value);
    void save(E e);
    void update(E e);
}