package inventory.service;

import inventory.dao.RoleDAO;
import inventory.dao.entity.Role;
import inventory.model.paging;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional
public class RoleService {
    private final RoleDAO roleDAO;

    public RoleService(RoleDAO roleDAO) {
        this.roleDAO = roleDAO;
    }

    @Transactional(readOnly = true)
    public List<Role> FindByProperty(String name, Object value) {
        return roleDAO.findByProperty(name, value);
    }

    public void SaveRole(Role role) {
        Instant now = Instant.now();
        role.setActiveFlag(1);
        role.setCreateDate(now);
        role.setUpdateDate(now);
        roleDAO.save(role);
    }

    public void UpdateRole(Role role) {
        Role existing = roleDAO.findById(Role.class, role.getId());
        if (existing == null || !Integer.valueOf(1).equals(existing.getActiveFlag())) {
            throw new IllegalArgumentException("Vai trò không tồn tại.");
        }
        existing.setRoleName(role.getRoleName());
        existing.setDescription(role.getDescription());
        existing.setUpdateDate(Instant.now());
        roleDAO.update(existing); // ĐÃ SỬA: lưu existing thay vì role từ form
    }

    public void DeleteRole(Role role) {
        Role existing = roleDAO.findById(Role.class, role.getId());
        if (existing == null) return;
        existing.setActiveFlag(0);
        existing.setUpdateDate(Instant.now());
        roleDAO.update(existing);
    }

    @Transactional(readOnly = true)
    public List<Role> findAll(Role role, paging paging) {
        StringBuilder sb = new StringBuilder();
        Map<String, Object> map = new HashMap<>();
        if (role != null) {
            // ĐÃ SỬA: đúng tên thuộc tính roleName & description
            if (role.getRoleName() != null && !role.getRoleName().isBlank()) {
                sb.append(" and model.roleName like :roleName");
                map.put("roleName", "%" + role.getRoleName().trim() + "%");
            }
            if (role.getDescription() != null && !role.getDescription().isBlank()) {
                sb.append(" and model.description like :description");
                map.put("description", "%" + role.getDescription().trim() + "%");
            }
        }
        return roleDAO.findAll(sb.toString(), map, paging);
    }

    @Transactional(readOnly = true)
    public Role findRoleById(int id) {
        Role r = roleDAO.findById(Role.class, id);
        return (r != null && Integer.valueOf(1).equals(r.getActiveFlag())) ? r : null;
    }
}