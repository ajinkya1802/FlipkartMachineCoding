package org.example.entity;

import org.example.enums.PartnerStatus;
import org.example.exceptions.DomainException;

import java.util.Objects;

public class DeliveryPartner {
    private final String id;
    private final String name;
    private PartnerStatus status = PartnerStatus.AVAILABLE;
    private String currentOrderId;
    private int completedDeliveries;
    private int ratingSum;
    private int ratingCount;

    public DeliveryPartner(String id, String name) {
        this.id = Objects.requireNonNull(id);
        this.name = Objects.requireNonNull(name);
    }

    public synchronized String getId() {
        return id;
    }

    public synchronized String getName() {
        return name;
    }

    public synchronized PartnerStatus getStatus() {
        return status;
    }

    public synchronized String getCurrentOrderId() {
        return currentOrderId;
    }

    public synchronized int getCompletedDeliveries() {
        return completedDeliveries;
    }

    public synchronized double getAverageRating() {
        return ratingCount == 0 ? 0.0 : (double) ratingSum / ratingCount;
    }

    public synchronized void assignOrder(String orderId) {
        this.status = PartnerStatus.BUSY;
        this.currentOrderId = orderId;
    }

    public synchronized void release() {
        this.status = PartnerStatus.AVAILABLE;
        this.currentOrderId = null;
    }

    public synchronized void completeDelivery() {
        this.completedDeliveries++;
        release();
    }

    public synchronized void addRating(int rating) {
        if (rating < 1 || rating > 5) {
            throw new DomainException("Rating must be between 1 and 5");
        }
        this.ratingSum += rating;
        this.ratingCount++;
    }

    @Override
    public synchronized String toString() {
        return String.format("Partner{id='%s', name='%s', status=%s, order=%s, deliveries=%d, rating=%.2f}",
                id, name, status, currentOrderId, completedDeliveries, getAverageRating());
    }
}