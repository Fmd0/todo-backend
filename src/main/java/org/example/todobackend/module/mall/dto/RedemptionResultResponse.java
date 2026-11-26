package org.example.todobackend.module.mall.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 兑换结果：扣减后的积分概况 + 本次兑换记录。
 */
@Schema(name = "RedemptionResult", description = "兑换结果")
public record RedemptionResultResponse(

        @Schema(description = "扣减后的积分概况")
        MallProfileResponse profile,

        @Schema(description = "本次兑换记录")
        RedeemedGiftResponse redemption) {
}
