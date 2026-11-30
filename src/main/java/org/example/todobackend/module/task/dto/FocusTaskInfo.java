package org.example.todobackend.module.task.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class FocusTaskInfo {

    private String id;

    private int durationMinutes;

    private long focusedSeconds;

    private boolean completed;
}
