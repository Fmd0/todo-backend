package org.example.todobackend.module.focus.mapper;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/**
 * 每日专注聚合行。
 */
@Getter
@Setter
public class DailyFocusAggregate {

    private LocalDate focusDate;

    private long focusSeconds;
}
