package org.example.todobackend.module.task.service;

public interface ActiveFocusChecker {

    boolean isTaskInActiveFocus(String userId, String taskId);
}
