package org.example.todobackend.module.focus.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.todobackend.common.jackson.StrictIntegerDeserializer;
import org.example.todobackend.common.jackson.StrictStringDeserializer;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "FocusStartRequest", description = "开始任务专注或自由专注")
public class FocusStartRequest {

    @Schema(description = "任务 ID；省略或 null 表示自由专注", example = "5f0c2a7e-8b1d-4c3e-9a2f-0d6b7c8e9f10")
    @JsonDeserialize(using = StrictStringDeserializer.class)
    private String taskId;

    @Schema(description = "计划专注秒数；自由专注 60–3600", example = "1800")
    @JsonDeserialize(using = StrictIntegerDeserializer.class)
    private Integer plannedSeconds;
}
