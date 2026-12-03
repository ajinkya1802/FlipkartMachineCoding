package org.example.service;

import org.example.dao.DeliveryPartnerDao;
import org.example.dao.OrderDao;
import org.example.entity.DeliveryPartner;
import org.example.entity.Order;
import org.example.enums.OrderStatus;
import org.example.exceptions.DomainException;

import java.util.Comparator;
import java.util.List;

public class RatingAndDashboardService {
    private final OrderDao orderDao;
    private final DeliveryPartnerDao partnerDao;
    private final NotificationService notifications;

    public RatingAndDashboardService(OrderDao orderDao,
                                     DeliveryPartnerDao partnerDao,
                                     NotificationService notifications) {
        this.orderDao = orderDao;
        this.partnerDao = partnerDao;
        this.notifications = notifications;
    }

    public void ratePartner(String customerId, String orderId, int rating) {
        Order order = orderDao.findByIdOrThrow(orderId);
        if (!order.getCustomerId().equals(customerId)) {
            throw new DomainException("Customer " + customerId + " is not owner of order " + orderId);
        }
        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new DomainException("Can rate only DELIVERED orders");
        }
        synchronized (order) {
            if (order.getRating() != null) {
                throw new DomainException("Order " + orderId + " already rated");
            }
            order.setRating(rating);
        }
        DeliveryPartner partner = partnerDao.findByIdOrThrow(order.getAssignedPartnerId());
        partner.addRating(rating);
        notifications.publish("Partner " + partner.getId() + " received rating " + rating + " for order " + orderId);
    }

    public List<DeliveryPartner> getTopPartners(int limit) {
        return partnerDao.findAll().stream()
                .sorted(Comparator.comparingInt(DeliveryPartner::getCompletedDeliveries).reversed()
                        .thenComparing(Comparator.comparingDouble(DeliveryPartner::getAverageRating).reversed())
                        .thenComparing(DeliveryPartner::getId))
                .limit(Math.max(0, limit))
                .toList();
    }
}
