package inventory.dao;

import inventory.dao.entity.ServiceTicket;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
@Transactional
public class ServiceTicketDAOImpl extends BaseDAOimpl<ServiceTicket> implements ServiceTicketDAO {

    @Override
    public List<ServiceTicket> findByUserId(int userId) {
        String hql = "select t from " + ServiceTicket.class.getName() + " as t "
                + "left join fetch t.product "
                + "where t.user.id = :userId and t.activeFlag = 1 "
                + "order by t.createDate desc";
        return getSession().createQuery(hql, ServiceTicket.class)
                .setParameter("userId", userId)
                .list();
    }

    @Override
    public ServiceTicket findByTicketCode(String ticketCode) {
        if (ticketCode == null || ticketCode.isBlank()) {
            return null;
        }
        String hql = "select t from " + ServiceTicket.class.getName() + " as t "
                + "left join fetch t.product "
                + "left join fetch t.user "
                + "where upper(t.ticketCode) = :code and t.activeFlag = 1";
        List<ServiceTicket> list = getSession().createQuery(hql, ServiceTicket.class)
                .setParameter("code", ticketCode.trim().toUpperCase())
                .setMaxResults(1)
                .list();
        return list.isEmpty() ? null : list.get(0);
    }
}
