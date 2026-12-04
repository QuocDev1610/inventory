package inventory.dao;

import inventory.dao.entity.Auth;
import java.util.List;

public interface AuthDAO extends baseDAO<Auth> {
    List<Auth> findByRoleAndMenu(int roleId, int menuId);
}
