package inventory.service;

import inventory.dao.SupplierDAO;
import inventory.dao.entity.Supplier;
import inventory.model.paging;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional
public class SupplierService {
    private static final Logger log = LoggerFactory.getLogger(SupplierService.class);
    private final SupplierDAO supplierDAO;

    public SupplierService(SupplierDAO supplierDAO) {
        this.supplierDAO = supplierDAO;
    }

    @Transactional(readOnly = true)
    public List<Supplier> findAll(Supplier filter, paging paging) {
        StringBuilder query = new StringBuilder();
        Map<String, Object> params = new HashMap<>();

        if (filter != null) {
            if (filter.getCode() != null && !filter.getCode().isBlank()) {
                query.append(" and model.code like :code");
                params.put("code", "%" + filter.getCode().trim() + "%");
            }
            if (filter.getName() != null && !filter.getName().isBlank()) {
                query.append(" and model.name like :name");
                params.put("name", "%" + filter.getName().trim() + "%");
            }
            if (filter.getPhone() != null && !filter.getPhone().isBlank()) {
                query.append(" and model.phone like :phone");
                params.put("phone", "%" + filter.getPhone().trim() + "%");
            }
        }
        query.append(" order by model.updateDate desc");
        return supplierDAO.findAll(query.toString(), params, paging);
    }

    @Transactional(readOnly = true)
    public List<Supplier> findByCode(String code) {
        return supplierDAO.findByProperty("code", code);
    }

    @Transactional(readOnly = true)
    public Supplier findById(int id) {
        Supplier s = supplierDAO.findById(Supplier.class, id);
        return (s != null && Integer.valueOf(1).equals(s.getActiveFlag())) ? s : null;
    }

    @Transactional(readOnly = true)
    public Map<String, String> buildSupplierMap() {
        List<Supplier> suppliers = findAll(null, null);
        Map<String, String> map = new LinkedHashMap<>();
        for (Supplier s : suppliers) {
            map.put(String.valueOf(s.getId()), s.getName() + " (" + s.getCode() + ")");
        }
        return map;
    }

    public void save(Supplier supplier) {
        Instant now = Instant.now();
        supplier.setCode(supplier.getCode().trim());
        supplier.setName(supplier.getName().trim());
        supplier.setActiveFlag(1);
        supplier.setCreateDate(now);
        supplier.setUpdateDate(now);
        supplierDAO.save(supplier);
        log.info("Created supplier code={}", supplier.getCode());
    }

    public void update(Supplier formSupplier) {
        Supplier existing = findById(formSupplier.getId());
        if (existing == null) {
            throw new IllegalArgumentException("Nhà cung cấp không tồn tại.");
        }
        existing.setCode(formSupplier.getCode().trim());
        existing.setName(formSupplier.getName().trim());
        existing.setPhone(formSupplier.getPhone());
        existing.setEmail(formSupplier.getEmail());
        existing.setAddress(formSupplier.getAddress());
        existing.setTaxCode(formSupplier.getTaxCode());
        existing.setContactPerson(formSupplier.getContactPerson());
        existing.setNotes(formSupplier.getNotes());
        existing.setUpdateDate(Instant.now());
        supplierDAO.update(existing);
        log.info("Updated supplier id={}", existing.getId());
    }

    public void delete(int id) {
        Supplier existing = findById(id);
        if (existing == null) return;
        existing.setActiveFlag(0);
        existing.setUpdateDate(Instant.now());
        supplierDAO.update(existing);
        log.info("Soft deleted supplier id={}", id);
    }
}
