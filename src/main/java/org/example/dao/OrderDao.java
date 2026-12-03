package org.example.dao;

import org.example.entity.Order;
import org.example.exceptions.DomainException;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class OrderDao {
    private final Map<String, Order> ordersById = new ConcurrentHashMap<>();
    private final Deque<String> pendingQueue = new ArrayDeque<>();

    public void saveOrderIfAbsent(Order order) {
        if (ordersById.putIfAbsent(order.getId(), order) != null) {
            throw new DomainException("Duplicate order id: " + order.getId());
        }
    }

    public Order findByIdOrThrow(String orderId) {
        Order order = ordersById.get(orderId);
        if (order == null) {
            throw new DomainException("Order not found: " + orderId);
        }
        return order;
    }

    public void enqueuePending(String orderId) {
        pendingQueue.addLast(orderId);
    }

    public String pollNextPending() {
        return pendingQueue.pollFirst();
    }

    public void removeFromQueue(String orderId) {
        pendingQueue.remove(orderId);
    }
}
