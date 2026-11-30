package org.example.todobackend.module.focus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.todobackend.module.task.dto.FocusTaskSummary;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "ActiveFocusResponse", description = "当前用户活跃专注会话")
public class ActiveFocusResponse {

    @Schema(description = "活跃会话；无活跃会话为 null", nullable = true)
    private FocusSessionResponse session;

    @Schema(description = "关联任务摘要；自由专注或任务不存在为 null", nullable = true)
    private FocusTaskSummary task;
}
