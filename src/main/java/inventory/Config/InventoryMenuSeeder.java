package inventory.Config;

import inventory.dao.AuthDAO;
import inventory.dao.MenuDAO;
import inventory.dao.RoleDAO;
import inventory.dao.entity.Auth;
import inventory.dao.entity.Menu;
import inventory.dao.entity.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.DependsOn;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * Tự động bổ sung menu và phân quyền cơ bản (nếu chưa có trong bảng menu/auth)
 * cho các phân hệ kho nâng cao: Nhà cung cấp, Kiểm kê kho, Cảnh báo tồn kho.
 * Chỉ gắn vào menu cha dạng thư mục (tránh biến menu đơn có URL thật thành dropdown).
 */
@Component

public class InventoryMenuSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(InventoryMenuSeeder.class);

    private final MenuDAO menuDAO;
    private final RoleDAO roleDAO;
    private final AuthDAO authDAO;

    public InventoryMenuSeeder(MenuDAO menuDAO, RoleDAO roleDAO, AuthDAO authDAO) {
        this.menuDAO = menuDAO;
        this.roleDAO = roleDAO;
        this.authDAO = authDAO;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        try {
            List<Menu> allMenus = menuDAO.findAllIncludingInactive("", null, null);
            List<Role> allRoles = roleDAO.findAll("", null, null);
            if (allMenus == null || allRoles == null || allRoles.isEmpty()) {
                return;
            }

            Map<Integer, Menu> menuById = new HashMap<>();
            Set<Integer> existingParentIds = new HashSet<>();
            for (Menu m : allMenus) {
                menuById.put(m.getId(), m);
                if (m.getParentId() != null && m.getParentId() > 0) {
                    existingParentIds.add(m.getParentId());
                }
            }

            Map<String, Menu> menuByUrl = new HashMap<>();
            int maxOrder = 0;
            Menu warehouseFolderParent = null;

            for (Menu m : allMenus) {
                if (m.getUrl() != null) {
                    menuByUrl.put(m.getUrl().trim(), m);
                }
                if (m.getParentId() != null && m.getParentId() == 0) {
                    if (m.getOrderIndex() != null && m.getOrderIndex() > maxOrder) {
                        maxOrder = m.getOrderIndex();
                    }
                    boolean isFolder = isFolderMenu(m, existingParentIds);
                    if (isFolder && m.getName() != null) {
                        String lowerName = m.getName().toLowerCase(Locale.ROOT);
                        if (lowerName.contains("kho") || lowerName.contains("stock") || lowerName.contains("product")) {
                            warehouseFolderParent = m;
                        }
                    }
                }
            }

            Menu stockMenu = menuByUrl.get("/product-in-stock/list");
            Set<Role> targetRoles = new LinkedHashSet<>();
            for (Role role : allRoles) {
                boolean isAdmin = role.getRoleName() != null
                        && role.getRoleName().toLowerCase(Locale.ROOT).contains("admin");
                boolean hasStockPerm = false;
                if (stockMenu != null) {
                    List<Auth> stockAuths = authDAO.findByRoleAndMenu(role.getId(), stockMenu.getId());
                    hasStockPerm = stockAuths.stream().anyMatch(a -> Integer.valueOf(1).equals(a.getPermission()));
                }
                if (isAdmin || hasStockPerm) {
                    targetRoles.add(role);
                }
            }

            if (targetRoles.isEmpty()) {
                return;
            }

            int targetParentId = (warehouseFolderParent != null) ? warehouseFolderParent.getId() : 0;
            ensureMenuAndAuth("/supplier/list", "Nhà cung cấp", targetParentId, maxOrder + 10, menuByUrl, menuById, existingParentIds, targetRoles);
            ensureMenuAndAuth("/stock-check/list", "Kiểm kê kho", targetParentId, maxOrder + 11, menuByUrl, menuById, existingParentIds, targetRoles);
            ensureMenuAndAuth("/stock-alert/list", "Cảnh báo tồn kho", targetParentId, maxOrder + 12, menuByUrl, menuById, existingParentIds, targetRoles);
        } catch (Exception ex) {
            log.warn("Skipped automatic menu bootstrap: {}", ex.getMessage());
        }
    }

    private boolean isFolderMenu(Menu m, Set<Integer> existingParentIds) {
        if (m == null) return false;
        String u = m.getUrl() != null ? m.getUrl().trim() : "";
        if (u.isEmpty() || "#".equals(u) || "/".equals(u)) {
            return true;
        }
        return existingParentIds.contains(m.getId()) && !u.contains("/list");
    }

    private void ensureMenuAndAuth(String url,
                                   String name,
                                   int parentId,
                                   int orderIndex,
                                   Map<String, Menu> menuByUrl,
                                   Map<Integer, Menu> menuById,
                                   Set<Integer> existingParentIds,
                                   Set<Role> targetRoles) {
        Menu menu = menuByUrl.get(url);
        Instant now = Instant.now();
        if (menu == null) {
            menu = new Menu();
            menu.setUrl(url);
            menu.setName(name);
            menu.setParentId(parentId);
            menu.setOrderIndex(orderIndex);
            menu.setActiveFlag(1);
            menu.setCreateDate(now);
            menu.setUpdateDate(now);
            menuDAO.save(menu);
            menuByUrl.put(url, menu);
            log.info("Auto-registered inventory menu: {} ({})", name, url);

            for (Role role : targetRoles) {
                List<Auth> existing = authDAO.findByRoleAndMenu(role.getId(), menu.getId());
                if (existing == null || existing.isEmpty()) {
                    Auth auth = new Auth();
                    auth.setRole(role);
                    auth.setMenu(menu);
                    auth.setPermission(1);
                    auth.setActiveFlag(1);
                    auth.setCreateDate(now);
                    auth.setUpdateDate(now);
                    authDAO.save(auth);
                }
            }
        } else if (menu.getParentId() != null && menu.getParentId() > 0) {
            // Tự sửa nếu trước đó từng gắn nhầm vào 1 menu lá có URL danh sách (như /product-in-stock/list)
            Menu currentParent = menuById.get(menu.getParentId());
            if (currentParent != null && !isFolderMenu(currentParent, existingParentIds)) {
                menu.setParentId(parentId);
                menu.setUpdateDate(now);
                menuDAO.update(menu);
                log.info("Repaired parentId for menu {} -> {}", url, parentId);
            }
        }
    }
}
