package org.example.util;

import org.example.entity.DeliveryPartner;

public class DeliveriesThenRatingStrategy implements PartnerRankingStrategy {
    @Override
    public int compare(DeliveryPartner p1, DeliveryPartner p2) {
        int deliveriesComparison = Integer.compare(p2.getCompletedDeliveries(), p1.getCompletedDeliveries());
        if (deliveriesComparison != 0) {
            return deliveriesComparison;
        }
        return Double.compare(p2.getAverageRating(), p1.getAverageRating());
    }
}
