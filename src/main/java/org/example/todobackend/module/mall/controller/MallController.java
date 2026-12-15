package org.example.todobackend.module.mall.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.todobackend.module.mall.dto.MallOverviewResponse;
import org.example.todobackend.module.mall.dto.RedeemedGiftResponse;
import org.example.todobackend.module.mall.dto.RedemptionResultResponse;
import org.example.todobackend.module.mall.service.MallService;
import org.example.todobackend.security.annotation.RequireRole;
import org.example.todobackend.security.role.RoleCode;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping(path = "/api/mall", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "积分商城", description = "商城概况、礼品兑换与兑换记录")
@SecurityRequirement(name = "bearerAuth")
public class MallController {

    private final MallService mallService;

    public MallController(MallService mallService) {
        this.mallService = mallService;
    }

    @Operation(summary = "获取商城概况", description = "礼品按 points、id 升序；不按余额过滤")
    @RequireRole(RoleCode.USER)
    @GetMapping("/overview")
    public MallOverviewResponse overview(@AuthenticationPrincipal(expression = "userId") String userId) {
        return mallService.getOverview(userId);
    }

    @Operation(summary = "兑换礼品", description = "价格以服务端当前礼品积分为准；不提供幂等键")
    @RequireRole(RoleCode.USER)
    @PostMapping("/items/{itemId}/redemptions")
    @ResponseStatus(HttpStatus.CREATED)
    public RedemptionResultResponse redeem(@AuthenticationPrincipal(expression = "userId") String userId,
                                           @PathVariable("itemId") String itemId) {
        return mallService.redeem(userId, itemId);
    }

    @Operation(summary = "查看已兑换礼品")
    @RequireRole(RoleCode.USER)
    @GetMapping("/redemptions")
    public List<RedeemedGiftResponse> redemptions(@AuthenticationPrincipal(expression = "userId") String userId) {
        return mallService.listRedemptions(userId);
    }
}
