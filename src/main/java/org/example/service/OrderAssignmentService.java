package org.example.service;

import org.example.dao.DeliveryPartnerDao;
import org.example.dao.OrderDao;
import org.example.entity.DeliveryPartner;
import org.example.entity.Order;
import org.example.enums.OrderStatus;

import java.util.Optional;

public class OrderAssignmentService {
    private final OrderDao orderDao;
    private final DeliveryPartnerDao partnerDao;
    private final NotificationService notifications;

    public OrderAssignmentService(OrderDao orderDao,
                                  DeliveryPartnerDao partnerDao,
                                  NotificationService notifications) {
        this.orderDao = orderDao;
        this.partnerDao = partnerDao;
        this.notifications = notifications;
    }

    // Caller must hold systemLock
    public void assignPendingOrdersLocked() {
        while (true) {
            Optional<DeliveryPartner> freePartnerOpt = partnerDao.findFirstAvailable();
            if (freePartnerOpt.isEmpty()) {
                break;
            }

            String nextOrderId = orderDao.pollNextPending();
            if (nextOrderId == null) {
                break;
            }

            Order order = orderDao.findByIdOrThrow(nextOrderId);
            if (order.getStatus() != OrderStatus.CREATED) {
                continue;
            }

            DeliveryPartner partner = freePartnerOpt.get();
            order.markAssigned(partner.getId());
            partner.assignOrder(order.getId());
            notifications.publish("Order " + order.getId() + " assigned to partner " + partner.getId());
        }
    }
}
