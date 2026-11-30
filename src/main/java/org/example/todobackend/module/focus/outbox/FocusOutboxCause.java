package org.example.todobackend.module.focus.outbox;

public enum FocusOutboxCause {

    HEARTBEAT("heartbeat"), PAUSE("pause"), COMPLETE("complete"), TERMINATE("terminate"), START_REPLACED(
        "start_replaced"), TASK_DELETED("task_deleted");

    private final String value;

    FocusOutboxCause(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
