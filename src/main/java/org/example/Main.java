package org.example;

import org.example.dao.CustomerDao;
import org.example.dao.DeliveryPartnerDao;
import org.example.dao.OrderDao;
import org.example.entity.DeliveryPartner;
import org.example.service.*;

import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

public class Main {
    public static void main(String[] args) {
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
        onboardingService.onboardCustomer("C2", "Meera");

        onboardingService.onboardDeliveryPartner("P1", "Vikram");
        onboardingService.onboardDeliveryPartner("P2", "Kabir");
        onboardingService.onboardDeliveryPartner("P3", "Ananya");

        // P1: 2 deliveries (ratings 4, 4 -> avg 4.00)
        fulfillmentService.createOrder("O1", "C1", "Paneer Bowl");
        fulfillmentService.pickUpOrder("P1", "O1");
        fulfillmentService.completeOrder("P1", "O1");
        ratingService.ratePartner("C1", "O1", 4);

        fulfillmentService.createOrder("O2", "C2", "Cold Brew");
        fulfillmentService.pickUpOrder("P1", "O2");
        fulfillmentService.completeOrder("P1", "O2");
        ratingService.ratePartner("C2", "O2", 4);

        // O3 is auto-assigned to P1 (first available partner)
        fulfillmentService.createOrder("O3", "C1", "Masala Dosa");
        fulfillmentService.pickUpOrder("P1", "O3");
        fulfillmentService.completeOrder("P1", "O3");
        ratingService.ratePartner("C1", "O3", 3);

        // Make P1 busy with O4 so O5 goes to P2; make P2 busy with O5 so O6 goes to P3
        fulfillmentService.createOrder("O4", "C1", "Hold Order P1"); // assigned to P1
        fulfillmentService.createOrder("O5", "C2", "Idli Vada");     // assigned to P2
        fulfillmentService.pickUpOrder("P2", "O5");
        fulfillmentService.completeOrder("P2", "O5");
        ratingService.ratePartner("C2", "O5", 4);

        fulfillmentService.createOrder("O6", "C1", "Filter Coffee"); // P1 still busy on O4; P2 free -> assigned to P2
        fulfillmentService.pickUpOrder("P2", "O6");
        fulfillmentService.completeOrder("P2", "O6");
        ratingService.ratePartner("C1", "O6", 2);

        // Free P1 by completing O4, then hold P1 and P2 so O7 goes to P3
        fulfillmentService.pickUpOrder("P1", "O4");
        fulfillmentService.completeOrder("P1", "O4");
        ratingService.ratePartner("C1", "O4", 4);

        fulfillmentService.createOrder("O7", "C1", "Hold Order P1"); // assigned to P1
        fulfillmentService.createOrder("O8", "C2", "Hold Order P2"); // assigned to P2
        fulfillmentService.createOrder("O9", "C2", "Thali Meal");    // P1 & P2 busy -> assigned to P3
        fulfillmentService.pickUpOrder("P3", "O9");
        fulfillmentService.completeOrder("P3", "O9");
        ratingService.ratePartner("C2", "O9", 5);

        // Clean up remaining in-flight hold orders (O7, O8)
        fulfillmentService.pickUpOrder("P1", "O7");
        fulfillmentService.completeOrder("P1", "O7");
        ratingService.ratePartner("C1", "O7", 4);

        fulfillmentService.pickUpOrder("P2", "O8");
        fulfillmentService.completeOrder("P2", "O8");
        ratingService.ratePartner("C2", "O8", 3);

        // Totals:
        // P1: 5 deliveries (O1:4, O2:4, O3:3, O4:4, O7:4) -> avg 3.80
        // P2: 3 deliveries (O5:4, O6:2, O8:3)           -> avg 3.00
        // P3: 1 delivery   (O9:5)                       -> avg 5.00
        List<DeliveryPartner> leaderboard = ratingService.getTopPartners(3);
        System.out.println("\nLeaderboard (Deliveries DESC, then Avg Rating DESC):");
        for (int i = 0; i < leaderboard.size(); i++) {
            System.out.printf("#%d -> %s%n", i + 1, leaderboard.get(i));
        }

        assert "P1".equals(leaderboard.get(0).getId()) : "Expected P1 at rank #1";
        assert "P2".equals(leaderboard.get(1).getId()) : "Expected P2 at rank #2";
        assert "P3".equals(leaderboard.get(2).getId()) : "Expected P3 at rank #3";

    }

}