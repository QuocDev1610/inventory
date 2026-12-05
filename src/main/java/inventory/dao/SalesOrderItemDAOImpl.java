package inventory.dao;

import inventory.dao.entity.SalesOrderItem;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class SalesOrderItemDAOImpl extends BaseDAOimpl<SalesOrderItem> implements SalesOrderItemDAO {
}
