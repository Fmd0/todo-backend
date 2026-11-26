package org.example.todobackend.module.mall.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 礼品对象。tag 无值时省略；不返回时间戳、库存或可兑换状态。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "MallItem", description = "积分商城礼品")
public record MallItemResponse(

        @Schema(description = "礼品 ID", example = "makeup-card")
        String id,

        @Schema(description = "礼品名称", example = "补签卡")
        String name,

        @Schema(description = "礼品说明", example = "补回一次漏签，连续记录不断档")
        String description,

        @Schema(description = "礼品 emoji", example = "🎟️")
        String emoji,

        @Schema(description = "礼品底色", example = "peach")
        String tone,

        @Schema(description = "兑换所需积分", example = "2000")
        int points,

        @Schema(description = "角标；无值时省略", example = "限量")
        String tag) {
}
