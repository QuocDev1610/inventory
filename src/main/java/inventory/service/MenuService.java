package inventory.service;

import inventory.dao.MenuDAO;
import inventory.dao.entity.Menu;
import inventory.model.paging;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Transactional
@Service
public class MenuService {
    private final MenuDAO menuDAO;

    public MenuService(MenuDAO menuDAO) {
        this.menuDAO = menuDAO;
    }

    @Transactional(readOnly = true)
    public List<Menu> getListMenu(paging paging, Menu menu) {
        StringBuilder queryStr = new StringBuilder();
        Map<String, Object> mapParams = new HashMap<>();
        if (menu != null && !StringUtils.isBlank(menu.getUrl())) {
            queryStr.append(" and model.url like :url");
            mapParams.put("url", "%" + menu.getUrl().trim() + "%");
        }
        return menuDAO.findAllIncludingInactive(queryStr.toString(), mapParams, paging);
    }

    @Transactional(readOnly = true)
    public Menu findById(int id) {
        return menuDAO.findById(Menu.class, id);
    }

    public void changeMenu(Menu menu) {
        Menu existing = menuDAO.findById(Menu.class, menu.getId());
        if (existing != null) {
            existing.setName(menu.getName());
            existing.setUrl(menu.getUrl());
            existing.setActiveFlag(menu.getActiveFlag()); // ĐÃ BỔ SUNG lưu trạng thái Enable/Disable!
            existing.setUpdateDate(Instant.now());
            menuDAO.update(existing);
        }
    }
}