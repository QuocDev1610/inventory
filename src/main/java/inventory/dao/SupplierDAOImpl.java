package inventory.dao;

import inventory.dao.entity.Supplier;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class SupplierDAOImpl extends BaseDAOimpl<Supplier> implements SupplierDAO {
}
