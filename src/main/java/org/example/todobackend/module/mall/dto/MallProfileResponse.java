package org.example.todobackend.module.mall.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 当前用户积分概况。
 */
@Schema(name = "MallProfile", description = "当前用户积分概况")
public record MallProfileResponse(

        @Schema(description = "当前积分余额", example = "36800")
        long points,

        @Schema(description = "上海自然日内正向 focus_reward 之和", example = "1800")
        long todayEarned,

        @Schema(description = "上海自然周内正向 focus_reward 之和", example = "12600")
        long weekEarned) {
}
