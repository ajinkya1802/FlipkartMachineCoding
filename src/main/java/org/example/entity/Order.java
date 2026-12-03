package org.example.entity;

import org.example.enums.OrderStatus;

import java.time.Instant;
import java.util.Objects;

public class Order {
    private final String id;
    private final String customerId;
    private final String itemName;
    private final Instant createdAt;
    private OrderStatus status = OrderStatus.CREATED;
    private String assignedPartnerId;
    private String cancelReason;
    private Integer rating;

    public Order(String id, String customerId, String itemName, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.customerId = Objects.requireNonNull(customerId);
        this.itemName = Objects.requireNonNull(itemName);
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public synchronized String getId() { return id; }
    public synchronized String getCustomerId() { return customerId; }
    public synchronized String getItemName() { return itemName; }
    public synchronized OrderStatus getStatus() { return status; }
    public synchronized String getAssignedPartnerId() { return assignedPartnerId; }
    public synchronized Integer getRating() { return rating; }

    public synchronized void markAssigned(String partnerId) {
        this.assignedPartnerId = partnerId;
        this.status = OrderStatus.ASSIGNED;
    }

    public synchronized void markPickedUp() {
        this.status = OrderStatus.PICKED_UP;
    }

    public synchronized void markDelivered() {
        this.status = OrderStatus.DELIVERED;
    }

    public synchronized void markCanceled(String reason) {
        this.status = OrderStatus.CANCELED;
        this.cancelReason = reason;
    }

    public synchronized void setRating(int rating) {
        this.rating = rating;
    }

    @Override
    public synchronized String toString() {
        return String.format("Order{id='%s', customer='%s', item='%s', status=%s, partner=%s%s%s}",
                id, customerId, itemName, status, assignedPartnerId,
                cancelReason != null ? ", reason='" + cancelReason + "'" : "",
                rating != null ? ", rating=" + rating : "");
    }
}
