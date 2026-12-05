package inventory.dao;

import inventory.dao.entity.Voucher;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
@Transactional
public class VoucherDAOImpl extends BaseDAOimpl<Voucher> implements VoucherDAO {

    @Override
    public List<Voucher> findByCodeIgnoreCase(String code) {
        if (code == null || code.isBlank()) {
            return List.of();
        }
        String hql = "from " + Voucher.class.getName() + " as model where upper(model.code) = :code";
        return getSession().createQuery(hql, Voucher.class)
                .setParameter("code", code.trim().toUpperCase())
                .list();
    }
}
