package inventory.dao;

import inventory.dao.entity.StockCheck;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class StockCheckDAOImpl extends BaseDAOimpl<StockCheck> implements StockCheckDAO {
}
