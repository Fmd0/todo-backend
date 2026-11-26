package org.example.todobackend.module.mall.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 商城概况：当前用户积分 + 全部礼品。
 */
@Schema(name = "MallOverview", description = "商城概况")
public record MallOverviewResponse(

        @Schema(description = "当前用户积分概况")
        MallProfileResponse profile,

        @Schema(description = "礼品列表，按 points、id 升序")
        List<MallItemResponse> items) {
}
