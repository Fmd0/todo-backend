package org.example.todobackend.module.mall.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "MallOverview", description = "商城概况")
public class MallOverviewResponse {

    @Schema(description = "当前用户积分概况")
    private MallProfileResponse profile;

    @Schema(description = "礼品列表，按 points、id 升序")
    private List<MallItemResponse> items;
}
