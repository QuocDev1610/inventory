package inventory.dao;

import inventory.dao.entity.Voucher;

import java.util.List;

public interface VoucherDAO extends baseDAO<Voucher> {
    List<Voucher> findByCodeIgnoreCase(String code);
}
