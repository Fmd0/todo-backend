package org.example.todobackend.module.focus.entity;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
public class UserFocusStreak {

    private String userId;

    private int currentStreakDays;

    private LocalDate lastQualifiedDate;

    private LocalDateTime updatedAt;
}
