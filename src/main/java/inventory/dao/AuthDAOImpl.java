package inventory.dao;

import inventory.dao.entity.Auth;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
@Transactional
public class AuthDAOImpl extends BaseDAOimpl<Auth> implements AuthDAO {
    @Override
    @Transactional(readOnly = true)
    public List<Auth> findByRoleAndMenu(int roleId, int menuId) {
        String hql = "from " + Auth.class.getName() + " as a where a.role.id = :roleId and a.menu.id = :menuId";
        return getSession().createQuery(hql, Auth.class)
                .setParameter("roleId", roleId)
                .setParameter("menuId", menuId)
                .list();
    }
}
