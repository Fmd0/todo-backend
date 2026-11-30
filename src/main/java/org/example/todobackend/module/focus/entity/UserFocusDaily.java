package org.example.todobackend.module.focus.entity;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
public class UserFocusDaily {

    private String userId;

    private LocalDate focusDate;

    private long focusSeconds;

    private boolean qualified;

    private LocalDateTime qualifiedAt;

    private LocalDateTime updatedAt;
}
