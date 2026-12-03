package org.example.service;

import org.example.entity.Customer;
import org.example.entity.DeliveryPartner;
import org.example.entity.Order;
import org.example.enums.OrderStatus;
import org.example.enums.PartnerStatus;
import org.example.exceptions.DomainException;
import org.example.util.NotificationListener;
import org.example.util.PartnerRankingStrategy;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;

public class OrderDeliveryService implements AutoCloseable {
    private final ConcurrentHashMap<String, Customer> customers = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, DeliveryPartner> partners = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Order> orders = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ScheduledFuture<?>> autoCancelTasks = new ConcurrentHashMap<>();

    private final Deque<String> pendingOrderQueue = new ArrayDeque<>();
    private final List<NotificationListener> listeners = new CopyOnWriteArrayList<>();
    private final ReentrantLock stateLock = new ReentrantLock(true);
    private final ScheduledExecutorService scheduler;
    private final long autoCancelDelaySeconds;

    public OrderDeliveryService() {
        this(TimeUnit.MINUTES.toSeconds(30)); // 30 minutes per bonus requirement
    }

    public OrderDeliveryService(long autoCancelDelaySeconds) {
        this.autoCancelDelaySeconds = autoCancelDelaySeconds;
        this.scheduler = Executors.newScheduledThreadPool(2, r -> {
            Thread t = new Thread(r, "order-autocancel-worker");
            t.setDaemon(true);
            return t;
        });
    }

    public void registerListener(NotificationListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    private void notifyEvent(String message) {
        for (NotificationListener listener : listeners) {
            listener.onNotify(message);
        }
    }

    // 1. Onboarding
    public void onboardCustomer(String customerId, String name) {
        Customer customer = new Customer(customerId, name);
        if (customers.putIfAbsent(customerId, customer) != null) {
            throw new DomainException("Customer already exists: " + customerId);
        }
        notifyEvent("Onboarded customer " + customerId + " (" + name + ")");
    }

    public void onboardDeliveryPartner(String partnerId, String name) {
        DeliveryPartner partner = new DeliveryPartner(partnerId, name);
        stateLock.lock();
        try {
            if (partners.putIfAbsent(partnerId, partner) != null) {
                throw new DomainException("Delivery partner already exists: " + partnerId);
            }
            notifyEvent("Onboarded delivery partner " + partnerId + " (" + name + ")");
            assignQueuedOrdersLocked();
        } finally {
            stateLock.unlock();
        }
    }

    // 2. Order Placement
    public Order createOrder(String orderId, String customerId, String itemName) {
        if (!customers.containsKey(customerId)) {
            throw new DomainException("Unknown customer: " + customerId);
        }
        Order order = new Order(orderId, customerId, itemName, Instant.now());

        stateLock.lock();
        try {
            if (orders.putIfAbsent(orderId, order) != null) {
                throw new DomainException("Order already exists: " + orderId);
            }
            pendingOrderQueue.addLast(orderId);
            notifyEvent("Order " + orderId + " created by customer " + customerId + " for item '" + itemName + "'");
            assignQueuedOrdersLocked();
        } finally {
            stateLock.unlock();
        }

        scheduleAutoCancel(orderId);
        return order;
    }

    // Customer cancellation
    public void cancelOrder(String orderId) {
        cancelOrderInternal(orderId, "Canceled by customer");
    }

    private void cancelOrderInternal(String orderId, String reason) {
        Order order = getOrderOrThrow(orderId);
        DeliveryPartner partnerToFree = null;

        stateLock.lock();
        try {
            OrderStatus current = order.getStatus();
            if (current == OrderStatus.PICKED_UP || current == OrderStatus.DELIVERED) {
                throw new DomainException("Order " + orderId + " cannot be canceled in status " + current);
            }
            if (current == OrderStatus.CANCELED) {
                return; // Idempotent/already canceled
            }

            order.markCanceled(reason);
            pendingOrderQueue.remove(orderId);

            String assignedPartnerId = order.getAssignedPartnerId();
            if (assignedPartnerId != null) {
                partnerToFree = partners.get(assignedPartnerId);
                if (partnerToFree != null) {
                    partnerToFree.release();
                }
            }

            notifyEvent("Order " + orderId + " canceled (" + reason + ")");
            if (partnerToFree != null) {
                notifyEvent("Partner " + partnerToFree.getId() + " is now AVAILABLE after order " + orderId + " cancellation");
            }
            assignQueuedOrdersLocked();
        } finally {
            stateLock.unlock();
        }

        cancelAutoCancelTimer(orderId);
    }

    // 3. Pickup & Fulfillment
    public void pickUpOrder(String partnerId, String orderId) {
        DeliveryPartner partner = getPartnerOrThrow(partnerId);
        Order order = getOrderOrThrow(orderId);

        stateLock.lock();
        try {
            if (order.getStatus() != OrderStatus.ASSIGNED || !partnerId.equals(order.getAssignedPartnerId())) {
                throw new DomainException("Order " + orderId + " is not assigned to partner " + partnerId +
                        " (status=" + order.getStatus() + ")");
            }
            if (partner.getStatus() != PartnerStatus.BUSY || !orderId.equals(partner.getCurrentOrderId())) {
                throw new DomainException("Partner " + partnerId + " is not in valid state to pick up order " + orderId);
            }

            order.markPickedUp();
            notifyEvent("Partner " + partnerId + " picked up order " + orderId + " (cancellation locked)");
        } finally {
            stateLock.unlock();
        }

        // Once picked up, order cannot be canceled by customer or system auto-cancel
        cancelAutoCancelTimer(orderId);
    }

    public void completeOrder(String partnerId, String orderId) {
        DeliveryPartner partner = getPartnerOrThrow(partnerId);
        Order order = getOrderOrThrow(orderId);

        stateLock.lock();
        try {
            if (order.getStatus() != OrderStatus.PICKED_UP || !partnerId.equals(order.getAssignedPartnerId())) {
                throw new DomainException("Order " + orderId + " must be PICKED_UP by partner " + partnerId +
                        " to be completed (status=" + order.getStatus() + ")");
            }

            order.markDelivered();
            partner.completeDelivery();
            notifyEvent("Partner " + partnerId + " delivered order " + orderId);

            assignQueuedOrdersLocked();
        } finally {
            stateLock.unlock();
        }
    }

    // Bonus: Ratings
    public void rateDeliveryPartner(String customerId, String orderId, int rating) {
        Order order = getOrderOrThrow(orderId);
        if (!order.getCustomerId().equals(customerId)) {
            throw new DomainException("Customer " + customerId + " did not place order " + orderId);
        }
        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new DomainException("Rating allowed only after successful delivery for order " + orderId);
        }
        synchronized (order) {
            if (order.getRating() != null) {
                throw new DomainException("Order " + orderId + " has already been rated");
            }
            order.setRating(rating);
        }
        DeliveryPartner partner = getPartnerOrThrow(order.getAssignedPartnerId());
        partner.addRating(rating);
        notifyEvent("Customer " + customerId + " rated partner " + partner.getId() + " with " + rating + "/5 for order " + orderId);
    }

    // Bonus: Dashboard
    public List<DeliveryPartner> getTopDeliveryPartners(int limit, PartnerRankingStrategy strategy) {
        List<DeliveryPartner> list = new ArrayList<>(partners.values());
        list.sort(strategy);
        return list.subList(0, Math.min(limit, list.size()));
    }

    // 4. Status Tracking
    public Order showOrderStatus(String orderId) {
        return getOrderOrThrow(orderId);
    }

    public DeliveryPartner showDeliveryPartnerStatus(String partnerId) {
        return getPartnerOrThrow(partnerId);
    }

    // Must be called while holding stateLock
    private void assignQueuedOrdersLocked() {
        while (!pendingOrderQueue.isEmpty()) {
            DeliveryPartner freePartner = findAvailablePartner();
            if (freePartner == null) {
                break;
            }

            String nextOrderId = pendingOrderQueue.pollFirst();
            if (nextOrderId == null) {
                break;
            }

            Order order = orders.get(nextOrderId);
            if (order == null || order.getStatus() != OrderStatus.CREATED) {
                continue; // Skip canceled or already handled orders
            }

            order.markAssigned(freePartner.getId());
            freePartner.assignOrder(order.getId());
            notifyEvent("Assigned order " + order.getId() + " to partner " + freePartner.getId());
        }
    }

    private DeliveryPartner findAvailablePartner() {
        for (DeliveryPartner partner : partners.values()) {
            if (partner.getStatus() == PartnerStatus.AVAILABLE) {
                return partner;
            }
        }
        return null;
    }

    private void scheduleAutoCancel(String orderId) {
        ScheduledFuture<?> future = scheduler.schedule(() -> {
            try {
                Order order = orders.get(orderId);
                if (order != null && order.getStatus() != OrderStatus.PICKED_UP && order.getStatus() != OrderStatus.DELIVERED) {
                    cancelOrderInternal(orderId, "Auto-canceled after timeout without pickup");
                }
            } catch (Exception ex) {
                notifyEvent("Auto-cancel check error for order " + orderId + ": " + ex.getMessage());
            }
        }, autoCancelDelaySeconds, TimeUnit.SECONDS);

        autoCancelTasks.put(orderId, future);
    }

    private void cancelAutoCancelTimer(String orderId) {
        ScheduledFuture<?> future = autoCancelTasks.remove(orderId);
        if (future != null) {
            future.cancel(false);
        }
    }

    private Customer getCustomerOrThrow(String customerId) {
        Customer c = customers.get(customerId);
        if (c == null) throw new DomainException("Customer not found: " + customerId);
        return c;
    }

    private DeliveryPartner getPartnerOrThrow(String partnerId) {
        DeliveryPartner p = partners.get(partnerId);
        if (p == null) throw new DomainException("Delivery partner not found: " + partnerId);
        return p;
    }

    private Order getOrderOrThrow(String orderId) {
        Order o = orders.get(orderId);
        if (o == null) throw new DomainException("Order not found: " + orderId);
        return o;
    }

    @Override
    public void close() {
        scheduler.shutdownNow();
    }
}
