package org.example.todobackend.module.task.dto;

/**
 * 专注结算需要的任务快照，不通过 HTTP 暴露。
 *
 * @param id              任务 ID
 * @param durationMinutes 当前计划时长（分钟）
 * @param focusedSeconds  当前累计专注秒数
 * @param completed       当前是否已完成
 */
public record FocusTaskInfo(String id,
                            int durationMinutes,
                            long focusedSeconds,
                            boolean completed) {
}
