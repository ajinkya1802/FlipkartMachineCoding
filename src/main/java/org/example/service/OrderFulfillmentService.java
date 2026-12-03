package org.example.service;

import org.example.dao.CustomerDao;
import org.example.dao.DeliveryPartnerDao;
import org.example.dao.OrderDao;
import org.example.entity.DeliveryPartner;
import org.example.entity.Order;
import org.example.enums.OrderStatus;
import org.example.exceptions.DomainException;

import java.time.Instant;
import java.util.concurrent.locks.ReentrantLock;

public class OrderFulfillmentService {
    private final CustomerDao customerDao;
    private final DeliveryPartnerDao partnerDao;
    private final OrderDao orderDao;
    private final OrderAssignmentService assignmentService;
    private final NotificationService notifications;
    private final ReentrantLock systemLock;

    public OrderFulfillmentService(CustomerDao customerDao,
                                   DeliveryPartnerDao partnerDao,
                                   OrderDao orderDao,
                                   OrderAssignmentService assignmentService,
                                   NotificationService notifications,
                                   ReentrantLock systemLock) {
        this.customerDao = customerDao;
        this.partnerDao = partnerDao;
        this.orderDao = orderDao;
        this.assignmentService = assignmentService;
        this.notifications = notifications;
        this.systemLock = systemLock;
    }

    public Order createOrder(String orderId, String customerId, String itemName) {
        customerDao.findByIdOrThrow(customerId);
        Order order = new Order(orderId, customerId, itemName, Instant.now());

        systemLock.lock();
        try {
            orderDao.saveOrderIfAbsent(order);
            orderDao.enqueuePending(orderId);
            notifications.publish("Order created: " + orderId + " for customer " + customerId);
            assignmentService.assignPendingOrdersLocked();
        } finally {
            systemLock.unlock();
        }

        return order;
    }

    public void cancelOrder(String orderId) {
        cancelInternal(orderId, "Canceled by customer");
    }

    private void cancelInternal(String orderId, String reason) {
        Order order = orderDao.findByIdOrThrow(orderId);

        systemLock.lock();
        try {
            OrderStatus status = order.getStatus();
            if (status == OrderStatus.PICKED_UP || status == OrderStatus.DELIVERED) {
                throw new DomainException("Cannot cancel order " + orderId + " in state " + status);
            }
            if (status == OrderStatus.CANCELED) {
                return;
            }

            order.markCanceled(reason);
            orderDao.removeFromQueue(orderId);

            String partnerId = order.getAssignedPartnerId();
            if (partnerId != null) {
                DeliveryPartner partner = partnerDao.findByIdOrThrow(partnerId);
                partner.release();
                notifications.publish("Partner " + partnerId + " released from canceled order " + orderId);
            }

            notifications.publish("Order " + orderId + " canceled (" + reason + ")");
            assignmentService.assignPendingOrdersLocked();
        } finally {
            systemLock.unlock();
        }
    }

    public void pickUpOrder(String partnerId, String orderId) {
        DeliveryPartner partner = partnerDao.findByIdOrThrow(partnerId);
        Order order = orderDao.findByIdOrThrow(orderId);

        systemLock.lock();
        try {
            if (order.getStatus() != OrderStatus.ASSIGNED || !partnerId.equals(order.getAssignedPartnerId())) {
                throw new DomainException("Order " + orderId + " not assigned to partner " + partnerId);
            }
            order.markPickedUp();
            notifications.publish("Partner " + partnerId + " picked up order " + orderId);
        } finally {
            systemLock.unlock();
        }
    }

    public void completeOrder(String partnerId, String orderId) {
        DeliveryPartner partner = partnerDao.findByIdOrThrow(partnerId);
        Order order = orderDao.findByIdOrThrow(orderId);

        systemLock.lock();
        try {
            if (order.getStatus() != OrderStatus.PICKED_UP || !partnerId.equals(order.getAssignedPartnerId())) {
                throw new DomainException("Order " + orderId + " is not PICKED_UP by partner " + partnerId);
            }
            order.markDelivered();
            partner.completeDelivery();
            notifications.publish("Partner " + partnerId + " delivered order " + orderId);
            assignmentService.assignPendingOrdersLocked();
        } finally {
            systemLock.unlock();
        }
    }
}
