package inventory.dao;

import inventory.dao.entity.ServiceTicket;

import java.util.List;

public interface ServiceTicketDAO extends baseDAO<ServiceTicket> {
    List<ServiceTicket> findByUserId(int userId);
    ServiceTicket findByTicketCode(String ticketCode);
}
