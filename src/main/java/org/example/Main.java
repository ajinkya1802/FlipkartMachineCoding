package org.example;

import org.example.dao.CustomerDao;
import org.example.dao.DeliveryPartnerDao;
import org.example.dao.OrderDao;
import org.example.service.*;

import java.util.concurrent.locks.ReentrantLock;

public class Main {
    public static void main(String[] args) throws Exception {

        ReentrantLock systemLock = new ReentrantLock(true);
        CustomerDao customerDao = new CustomerDao();
        DeliveryPartnerDao partnerDao = new DeliveryPartnerDao();
        OrderDao orderDao = new OrderDao();
        NotificationService notifications = new NotificationService();
        notifications.subscribe(msg -> System.out.println("[LOG] " + msg));

        OrderAssignmentService assignmentService =
                new OrderAssignmentService(orderDao, partnerDao, notifications);
        OnboardingService onboardingService =
                new OnboardingService(customerDao, partnerDao, assignmentService, notifications, systemLock);
        OrderFulfillmentService fulfillmentService =
                new OrderFulfillmentService(customerDao, partnerDao, orderDao, assignmentService, notifications, systemLock);
        RatingAndDashboardService ratingService =
                new RatingAndDashboardService(orderDao, partnerDao, notifications);

        onboardingService.onboardCustomer("C1", "Aarav");
        onboardingService.onboardDeliveryPartner("P1", "Vikram");

        fulfillmentService.createOrder("O1", "C1", "Idli Combo");
        fulfillmentService.pickUpOrder("P1", "O1");
        fulfillmentService.completeOrder("P1", "O1");
        ratingService.ratePartner("C1", "O1", 5);

        System.out.println("Order status: " + orderDao.findByIdOrThrow("O1"));
        System.out.println("Partner status: " + partnerDao.findByIdOrThrow("P1"));
        System.out.println("Leaderboard: " + ratingService.getTopPartners(3));
    }

}