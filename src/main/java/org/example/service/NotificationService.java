package org.example.service;

import org.example.util.NotificationListener;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class NotificationService {
    private final List<NotificationListener> listeners = new CopyOnWriteArrayList<>();

    public void subscribe(NotificationListener listener) {
        if (listener != null) listeners.add(listener);
    }

    public void publish(String message) {
        for (NotificationListener listener : listeners) {
            listener.onNotify(message);
        }
    }
}