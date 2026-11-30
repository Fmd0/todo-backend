package org.example.todobackend.module.mall.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "MallItem", description = "积分商城礼品")
public class MallItemResponse {

    @Schema(description = "礼品 ID", example = "makeup-card")
    private String id;

    @Schema(description = "礼品名称", example = "补签卡")
    private String name;

    @Schema(description = "礼品说明", example = "补回一次漏签，连续记录不断档")
    private String description;

    @Schema(description = "礼品 emoji", example = "🎟️")
    private String emoji;

    @Schema(description = "礼品底色", example = "peach")
    private String tone;

    @Schema(description = "兑换所需积分", example = "2000")
    private int points;

    @Schema(description = "角标；无值时省略", example = "限量")
    private String tag;
}
