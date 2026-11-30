package org.example.todobackend.module.focus.mapper;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class DailyFocusAggregate {

    private LocalDate focusDate;

    private long focusSeconds;
}
