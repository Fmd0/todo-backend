package org.example.todobackend.module.mall.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "RedemptionResult", description = "兑换结果")
public class RedemptionResultResponse {

    @Schema(description = "扣减后的积分概况")
    private MallProfileResponse profile;

    @Schema(description = "本次兑换记录")
    private RedeemedGiftResponse redemption;
}
