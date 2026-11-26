package org.example.todobackend.module.task.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import org.example.todobackend.common.jackson.StrictIntegerDeserializer;
import org.example.todobackend.common.jackson.StrictStringDeserializer;

/**
 * 新增与全量更新任务共用的请求体。
 *
 * <p>PUT 是全量快照：必填字段必须出现；emoji、iconTone、notes 省略、null 或空串均表示清空。
 * 不属于可编辑字段的请求字段由 Jackson 忽略。</p>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(name = "TaskSaveRequest", description = "新增或全量更新任务的请求")
public record TaskSaveRequest(

        @Schema(description = "任务标题，1–200 个 Unicode 码点", example = "写周报")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String title,

        @Schema(description = "计划专注时长（分钟），1–5999 的整数", example = "30")
        @JsonDeserialize(using = StrictIntegerDeserializer.class)
        Integer durationMinutes,

        @Schema(description = "时间段：anytime/morning/afternoon/evening", example = "afternoon")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String timeType,

        @Schema(description = "归属日期，格式 YYYY-MM-DD", example = "2026-11-25")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String date,

        @Schema(description = "任务图标 emoji，1–32 个码点；空串表示清空", example = "📝")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String emoji,

        @Schema(description = "图标背景，缺省/空串按 neutral 处理", example = "afternoon")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String iconTone,

        @Schema(description = "备注，最多 2000 个码点；空串表示清空", example = "先整理数据")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String notes) {
}
