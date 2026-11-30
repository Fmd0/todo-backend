package org.example.todobackend.module.mall.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "MallProfile", description = "当前用户积分概况")
public class MallProfileResponse {

    @Schema(description = "当前积分余额", example = "36800")
    private long points;

    @Schema(description = "上海自然日内正向 focus_reward 之和", example = "1800")
    private long todayEarned;

    @Schema(description = "上海自然周内正向 focus_reward 之和", example = "12600")
    private long weekEarned;
}
