package org.example.dao;

import org.example.entity.DeliveryPartner;
import org.example.enums.PartnerStatus;
import org.example.exceptions.DomainException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class DeliveryPartnerDao {
    private final Map<String, DeliveryPartner> store = new ConcurrentHashMap<>();

    public void saveIfAbsent(DeliveryPartner partner) {
        if (store.putIfAbsent(partner.getId(), partner) != null) {
            throw new DomainException("Duplicate partner id: " + partner.getId());
        }
    }

    public DeliveryPartner findByIdOrThrow(String partnerId) {
        DeliveryPartner partner = store.get(partnerId);
        if (partner == null) {
            throw new DomainException("Delivery partner not found: " + partnerId);
        }
        return partner;
    }

    public Optional<DeliveryPartner> findFirstAvailable() {
        return store.values().stream()
                .filter(p -> p.getStatus() == PartnerStatus.AVAILABLE)
                .findFirst();
    }

    public List<DeliveryPartner> findAll() {
        return new ArrayList<>(store.values());
    }
}
