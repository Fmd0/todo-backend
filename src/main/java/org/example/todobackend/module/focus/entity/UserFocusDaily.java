package org.example.todobackend.module.focus.entity;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 用户每日专注汇总。
 */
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
