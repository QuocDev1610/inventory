package inventory.dao;

import inventory.dao.entity.UserCartItem;

import java.util.List;

public interface UserCartItemDAO extends baseDAO<UserCartItem> {
    List<UserCartItem> findByUserId(Integer userId);
    void deleteByUserId(Integer userId);
}
