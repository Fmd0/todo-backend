package org.example.todobackend.module.focus.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "FocusSession", description = "专注会话")
public class FocusSessionResponse {

    @Schema(description = "会话 ID", example = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d")
    private String id;

    @Schema(description = "任务 ID；自由专注为 null", example = "5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10")
    private String taskId;

    @Schema(description = "状态", example = "running")
    private String status;

    @Schema(description = "计划秒数", example = "1800")
    private int plannedSeconds;

    @Schema(description = "已结算秒数", example = "600")
    private int accumulatedSeconds;

    @Schema(description = "关联任务当前是否完成", example = "false")
    private boolean taskCompleted;

    @Schema(description = "开始时间（UTC）", example = "2026-11-26T05:00:00.000Z")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant startedAt;

    @Schema(description = "结束时间（UTC）；活跃会话为 null", example = "null")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant endedAt;

    @Schema(description = "结束原因；活跃会话为 null", example = "normal")
    private String endReason;

    @Schema(description = "服务端当前时间", example = "2026-11-26T05:10:00.000Z")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant serverTime;
}
