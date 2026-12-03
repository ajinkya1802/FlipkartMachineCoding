package org.example.entity;

import java.util.Objects;

public class Customer {
    private final String id;
    private final String name;

    public Customer(String id, String name) {
        this.id = Objects.requireNonNull(id, "customerId cannot be null");
        this.name = Objects.requireNonNull(name, "name cannot be null");
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
