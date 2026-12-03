package org.example.service;

import org.example.dao.CustomerDao;
import org.example.dao.DeliveryPartnerDao;
import org.example.entity.Customer;
import org.example.entity.DeliveryPartner;

import java.util.concurrent.locks.ReentrantLock;

public class OnboardingService {
    private final CustomerDao customerDao;
    private final DeliveryPartnerDao partnerDao;
    private final OrderAssignmentService assignmentService;
    private final NotificationService notifications;
    private final ReentrantLock systemLock;

    public OnboardingService(CustomerDao customerDao,
                             DeliveryPartnerDao partnerDao,
                             OrderAssignmentService assignmentService,
                             NotificationService notifications,
                             ReentrantLock systemLock) {
        this.customerDao = customerDao;
        this.partnerDao = partnerDao;
        this.assignmentService = assignmentService;
        this.notifications = notifications;
        this.systemLock = systemLock;
    }

    public void onboardCustomer(String customerId, String name) {
        customerDao.saveIfAbsent(new Customer(customerId, name));
        notifications.publish("Customer onboarded: " + customerId + " (" + name + ")");
    }

    public void onboardDeliveryPartner(String partnerId, String name) {
        systemLock.lock();
        try {
            partnerDao.saveIfAbsent(new DeliveryPartner(partnerId, name));
            notifications.publish("Delivery partner onboarded: " + partnerId + " (" + name + ")");
            assignmentService.assignPendingOrdersLocked();
        } finally {
            systemLock.unlock();
        }
    }
}
