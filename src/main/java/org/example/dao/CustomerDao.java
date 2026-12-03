package org.example.dao;

import org.example.entity.Customer;
import org.example.exceptions.DomainException;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class CustomerDao {
    private final Map<String, Customer> store = new ConcurrentHashMap<>();

    public void saveIfAbsent(Customer customer) {
        if (store.putIfAbsent(customer.getId(), customer) != null) {
            throw new DomainException("Duplicate customer id: " + customer.getId());
        }
    }

    public Customer findByIdOrThrow(String customerId) {
        Customer customer = store.get(customerId);
        if (customer == null) {
            throw new DomainException("Customer not found: " + customerId);
        }
        return customer;
    }
}
