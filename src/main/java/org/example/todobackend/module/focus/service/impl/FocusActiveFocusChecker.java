package org.example.todobackend.module.focus.service.impl;

import org.example.todobackend.module.focus.mapper.FocusSessionMapper;
import org.example.todobackend.module.task.service.ActiveFocusChecker;
import org.springframework.stereotype.Component;

@Component
public class FocusActiveFocusChecker implements ActiveFocusChecker {

    private final FocusSessionMapper focusSessionMapper;

    public FocusActiveFocusChecker(FocusSessionMapper focusSessionMapper) {
        this.focusSessionMapper = focusSessionMapper;
    }

    @Override
    public boolean isTaskInActiveFocus(String userId, String taskId) {
        return focusSessionMapper.existsActiveByTask(userId, taskId);
    }
}
