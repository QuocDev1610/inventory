package inventory.service;

import inventory.dao.RoleDAO;
import inventory.dao.UserDAO;
import inventory.dao.UserRoleDAO;
import inventory.dao.entity.Role;
import inventory.dao.entity.User;
import inventory.dao.entity.UserRole;
import inventory.model.paging;
import inventory.utils.HashingPassword;
import inventory.utils.constant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Transactional
@Service
public class UserService {
    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final RoleDAO roleDAO;
    private final UserDAO userDAO;
    private final UserRoleDAO userRoleDAO;

    public UserService(RoleDAO roleDAO, UserDAO userDAO, UserRoleDAO userRoleDAO) {
        this.roleDAO = roleDAO;
        this.userDAO = userDAO;
        this.userRoleDAO = userRoleDAO;
    }

    @Transactional(readOnly = true)
    public List<User> FindByProperty(String name, Object value) {
        return userDAO.findByProperty(name, value);
    }

    @Transactional(readOnly = true)
    public User findById(int id) {
        User u = userDAO.findById(User.class, id);
        return (u != null && Integer.valueOf(1).equals(u.getActiveFlag())) ? u : null;
    }

    public void SaveUser(User user) {
        Instant now = Instant.now();
        user.setActiveFlag(1);
        user.setCreateDate(now);
        user.setUpdateDate(now);
        user.setPassword(HashingPassword.hashPassword(user.getPassword()));
        userDAO.save(user);

        if (user.getRoleID() != null) {
            Role role = roleDAO.findById(Role.class, user.getRoleID());
            if (role == null) {
                throw new IllegalArgumentException("Vai trò không tồn tại.");
            }
            UserRole userRole = new UserRole();
            userRole.setUser(user);
            userRole.setRole(role);
            userRole.setActiveFlag(1);
            userRole.setCreateDate(now);
            userRole.setUpdateDate(now);
            userRoleDAO.save(userRole);
        }
        log.info("Created user userName={}", user.getUserName());
    }

    public void UpdateUser(User formUser) {
        User existing = userDAO.findById(User.class, formUser.getId());
        if (existing == null || !Integer.valueOf(1).equals(existing.getActiveFlag())) {
            throw new IllegalArgumentException("Không tìm thấy người dùng cần cập nhật.");
        }

        Instant now = Instant.now();
        existing.setUserName(formUser.getUserName());
        existing.setEmail(formUser.getEmail());
        existing.setName(formUser.getName());
        existing.setUpdateDate(now);

        // Chỉ đổi mật khẩu nếu có nhập mới; nếu không giữ nguyên mật khẩu cũ
        if (formUser.getPassword() != null && !formUser.getPassword().isBlank()) {
            existing.setPassword(HashingPassword.hashPassword(formUser.getPassword()));
        }

        // Nạp Role managed từ DB thay vì sửa role.setId(...)
        if (formUser.getRoleID() != null) {
            Role newRole = roleDAO.findById(Role.class, formUser.getRoleID());
            if (newRole == null) {
                throw new IllegalArgumentException("Vai trò không tồn tại.");
            }
            if (existing.getUserRoles() != null && !existing.getUserRoles().isEmpty()) {
                UserRole ur = existing.getUserRoles().iterator().next();
                ur.setRole(newRole);
                ur.setUpdateDate(now);
                userRoleDAO.update(ur);
            } else {
                UserRole ur = new UserRole();
                ur.setUser(existing);
                ur.setRole(newRole);
                ur.setActiveFlag(1);
                ur.setCreateDate(now);
                ur.setUpdateDate(now);
                userRoleDAO.save(ur);
            }
        }

        userDAO.update(existing); // ĐÃ SỬA: lưu existing chứ không phải formUser!
        log.info("Updated user id={}", existing.getId());
    }

    public void upgradePasswordToBcrypt(int userId, String rawPassword) {
        User existing = userDAO.findById(User.class, userId);
        if (existing != null) {
            existing.setPassword(HashingPassword.hashPassword(rawPassword));
            existing.setUpdateDate(Instant.now());
            userDAO.update(existing);
        }
    }

    public void DeleteUser(User user) {
        User existing = userDAO.findById(User.class, user.getId());
        if (existing == null) return;
        existing.setActiveFlag(0);
        existing.setUpdateDate(Instant.now());
        userDAO.update(existing);
    }

    @Transactional(readOnly = true)
    public List<User> findAll(User user, paging paging) {
        StringBuilder sb = new StringBuilder();
        Map<String, Object> map = new HashMap<>();
        if (user != null) {
            if (user.getUserName() != null && !user.getUserName().isBlank()) {
                sb.append(" and model.userName like :userName");
                map.put("userName", "%" + user.getUserName().trim() + "%");
            }
            if (user.getEmail() != null && !user.getEmail().isBlank()) {
                sb.append(" and model.email like :email");
                map.put("email", "%" + user.getEmail().trim() + "%");
            }
            if (user.getName() != null && !user.getName().isBlank()) {
                // ĐÃ SỬA: dùng LIKE thay vì '='
                sb.append(" and model.name like :name");
                map.put("name", "%" + user.getName().trim() + "%");
            }
        }
        return userDAO.findAll(sb.toString(), map, paging);
    }

    @Transactional(readOnly = true)
    public Role findRoleById(int id) {
        return roleDAO.findById(Role.class, id);
    }

    public User registerCustomer(String userName, String fullName, String email, String rawPassword) {
        String cleanUser = userName != null ? userName.trim() : "";
        String cleanName = fullName != null ? fullName.trim() : "";
        String cleanEmail = email != null ? email.trim() : "";

        if (cleanUser.length() < 3 || !cleanUser.matches("^[a-zA-Z0-9._-]{3,40}$")) {
            throw new IllegalArgumentException("Tên đăng nhập từ 3–40 ký tự, chỉ gồm chữ cái, số hoặc . _ -");
        }
        if (cleanName.length() < 2) {
            throw new IllegalArgumentException("Vui lòng nhập họ và tên đầy đủ.");
        }
        if (!cleanEmail.isEmpty() && !cleanEmail.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new IllegalArgumentException("Địa chỉ email không hợp lệ.");
        }
        if (rawPassword == null || rawPassword.length() < 6) {
            throw new IllegalArgumentException("Mật khẩu phải có ít nhất 6 ký tự.");
        }

        List<User> allSameName = userDAO.findAllIncludingInactive(
                " and lower(model.userName) = :un",
                Map.of("un", cleanUser.toLowerCase()),
                null
        );
        if (allSameName != null && !allSameName.isEmpty()) {
            throw new IllegalArgumentException("Tên đăng nhập '" + cleanUser + "' đã tồn tại, vui lòng chọn tên khác.");
        }

        Role customerRole = null;
        List<Role> roles = roleDAO.findAll("", null, null);
        if (roles != null) {
            for (Role r : roles) {
                if (constant.ROLE_CUSTOMER.equalsIgnoreCase(r.getRoleName())) {
                    customerRole = r;
                    break;
                }
            }
        }
        Instant now = Instant.now();
        if (customerRole == null) {
            customerRole = new Role();
            customerRole.setRoleName(constant.ROLE_CUSTOMER);
            customerRole.setDescription("Khách hàng mua sắm trực tuyến & theo dõi bảo hành");
            customerRole.setActiveFlag(1);
            customerRole.setCreateDate(now);
            customerRole.setUpdateDate(now);
            roleDAO.save(customerRole);
        }

        User user = new User();
        user.setUserName(cleanUser);
        user.setName(cleanName);
        user.setEmail(cleanEmail);
        user.setPassword(HashingPassword.hashPassword(rawPassword));
        user.setActiveFlag(1);
        user.setCreateDate(now);
        user.setUpdateDate(now);
        userDAO.save(user);

        UserRole ur = new UserRole();
        ur.setUser(user);
        ur.setRole(customerRole);
        ur.setActiveFlag(1);
        ur.setCreateDate(now);
        ur.setUpdateDate(now);
        userRoleDAO.save(ur);

        log.info("Registered new customer account userName={}", cleanUser);
        return user;
    }
}