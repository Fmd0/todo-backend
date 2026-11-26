package org.example.todobackend.module.mall.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.mall.dto.MallOverviewResponse;
import org.example.todobackend.module.mall.dto.RedeemedGiftResponse;
import org.example.todobackend.module.mall.dto.RedemptionResultResponse;
import org.example.todobackend.module.mall.service.MallService;
import org.example.todobackend.security.jwt.JwtPrincipal;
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

/**
 * 积分商城用户接口。当前用户只由访问令牌确定。
 */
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

    /**
     * 当前用户积分概况与全部礼品。
     */
    @Operation(summary = "获取商城概况", description = "礼品按 points、id 升序；不按余额过滤")
    @GetMapping("/overview")
    public MallOverviewResponse overview(@AuthenticationPrincipal JwtPrincipal principal) {
        return mallService.getOverview(userIdOf(principal));
    }

    /**
     * 兑换指定礼品，无请求体。
     */
    @Operation(summary = "兑换礼品", description = "价格以服务端当前礼品积分为准；不提供幂等键")
    @PostMapping("/items/{itemId}/redemptions")
    @ResponseStatus(HttpStatus.CREATED)
    public RedemptionResultResponse redeem(@AuthenticationPrincipal JwtPrincipal principal,
                                           @PathVariable("itemId") String itemId) {
        return mallService.redeem(userIdOf(principal), itemId);
    }

    /**
     * 当前用户已兑换礼品，最新在前。
     */
    @Operation(summary = "查看已兑换礼品")
    @GetMapping("/redemptions")
    public List<RedeemedGiftResponse> redemptions(@AuthenticationPrincipal JwtPrincipal principal) {
        return mallService.listRedemptions(userIdOf(principal));
    }

    private String userIdOf(JwtPrincipal principal) {
        if (principal == null || principal.userId() == null || principal.userId().isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.message());
        }
        return principal.userId();
    }
}
