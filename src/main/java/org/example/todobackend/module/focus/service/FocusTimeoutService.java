package org.example.todobackend.module.focus.service;

public interface FocusTimeoutService {

    boolean pauseIfStale(String sessionId, java.time.LocalDateTime now);
}
