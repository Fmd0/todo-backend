package org.example.todobackend.module.task.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.todobackend.common.jackson.StrictIntegerDeserializer;
import org.example.todobackend.common.jackson.StrictStringDeserializer;
import org.example.todobackend.common.jackson.StrictTrimmedStringDeserializer;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(name = "TaskSaveRequest", description = "新增或全量更新任务的请求")
public class TaskSaveRequest {

    @NotBlank(message = "任务标题不能为空")
    @Size(max = 200, message = "任务标题最多 200 个字符")
    @JsonDeserialize(using = StrictTrimmedStringDeserializer.class)
    @Schema(description = "任务标题，1–200 个字符", example = "写周报")
    private String title;

    @NotNull(message = "请输入专注时长")
    @Min(value = 1, message = "专注时长必须在 1 到 5999 分钟之间")
    @Max(value = 5999, message = "专注时长必须在 1 到 5999 分钟之间")
    @JsonDeserialize(using = StrictIntegerDeserializer.class)
    @Schema(description = "计划专注时长（分钟），1–5999 的整数", example = "30")
    private Integer durationMinutes;

    @NotBlank(message = "请选择任务时间段")
    @Pattern(regexp = "^(anytime|morning|afternoon|evening)$", message = "任务时间段不合法")
    @JsonDeserialize(using = StrictStringDeserializer.class)
    @Schema(description = "时间段：anytime/morning/afternoon/evening", example = "afternoon")
    private String timeType;

    @NotBlank(message = "请选择任务日期")
    @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$", message = "任务日期格式不正确")
    @JsonDeserialize(using = StrictStringDeserializer.class)
    @Schema(description = "归属日期，格式 YYYY-MM-DD", example = "2026-11-25")
    private String date;

    @Size(max = 32, message = "任务图标最多 32 个字符")
    @JsonDeserialize(using = StrictStringDeserializer.class)
    @Schema(description = "任务图标 emoji；空串表示清空", example = "📝")
    private String emoji;

    @Pattern(regexp = "^(morning|afternoon|evening|anytime|neutral)?$", message = "任务图标背景不合法")
    @JsonDeserialize(using = StrictStringDeserializer.class)
    @Schema(description = "图标背景，缺省/空串按 neutral 处理", example = "afternoon")
    private String iconTone;

    @Size(max = 2000, message = "备注最多 2000 个字符")
    @JsonDeserialize(using = StrictTrimmedStringDeserializer.class)
    @Schema(description = "备注，最多 2000 个字符；空串表示清空", example = "先整理数据")
    private String notes;
}
