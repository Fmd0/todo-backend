package org.example.todobackend.module.focus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import org.example.todobackend.module.task.dto.FocusTaskSummary;

/**
 * 当前活跃会话查询响应；无活跃会话时 session/task 均为 null。
 */
@Schema(name = "ActiveFocusResponse", description = "当前用户活跃专注会话")
public record ActiveFocusResponse(

        @Schema(description = "活跃会话；无活跃会话为 null", nullable = true)
        FocusSessionResponse session,

        @Schema(description = "关联任务摘要；自由专注或任务不存在为 null", nullable = true)
        FocusTaskSummary task) {
}
