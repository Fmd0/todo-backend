package org.example.todobackend.module.mall.controller;

import org.example.todobackend.common.config.SecurityConfig;
import org.example.todobackend.common.config.TimeConfig;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.mall.dto.MallItemResponse;
import org.example.todobackend.module.mall.dto.MallOverviewResponse;
import org.example.todobackend.module.mall.dto.MallProfileResponse;
import org.example.todobackend.module.mall.dto.RedeemedGiftResponse;
import org.example.todobackend.module.mall.dto.RedemptionResultResponse;
import org.example.todobackend.module.mall.service.MallService;
import org.example.todobackend.security.handler.RestAccessDeniedHandler;
import org.example.todobackend.security.handler.RestAuthenticationEntryPoint;
import org.example.todobackend.security.jwt.JwtTokenProvider;
import org.example.todobackend.support.AopTestConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = MallController.class,
        excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@ActiveProfiles("test")
@Import({
        SecurityConfig.class,
        AopTestConfig.class,
        TimeConfig.class,
        JwtTokenProvider.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class MallApiWebMvcTest {

    private static final String USER_ID = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
    private static final String ITEM_ID = "makeup-card";
    private static final Instant REDEEMED_AT = Instant.parse("2026-11-26T05:00:00Z");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtTokenProvider tokenProvider;

    @MockBean
    private MallService mallService;

    @Test
    void overviewWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/mall/overview"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.error.message").value("登录已失效，请重新登录"));

        verify(mallService, never()).getOverview(any());
    }

    @Test
    void overviewReturnsProfileAndItemsWithOptionalTagOmitted() throws Exception {
        when(mallService.getOverview(USER_ID)).thenReturn(new MallOverviewResponse(
                new MallProfileResponse(36800, 1800, 12600),
                List.of(new MallItemResponse(ITEM_ID, "补签卡", "补回一次漏签，连续记录不断档",
                        "🎟️", "peach", 2000, null))));

        mockMvc.perform(get("/api/mall/overview")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.profile.points").value(36800))
                .andExpect(jsonPath("$.profile.todayEarned").value(1800))
                .andExpect(jsonPath("$.profile.weekEarned").value(12600))
                .andExpect(jsonPath("$.items[0].id").value(ITEM_ID))
                .andExpect(jsonPath("$.items[0].name").value("补签卡"))
                .andExpect(jsonPath("$.items[0].emoji").value("🎟️"))
                .andExpect(jsonPath("$.items[0].tone").value("peach"))
                .andExpect(jsonPath("$.items[0].points").value(2000))
                .andExpect(jsonPath("$.items[0].tag").doesNotExist())
                .andExpect(jsonPath("$.items[0].createdAt").doesNotExist())
                .andExpect(jsonPath("$.items[0].updatedAt").doesNotExist())
                .andExpect(jsonPath("$.userId").doesNotExist())
                .andExpect(jsonPath("$.user_id").doesNotExist());
    }

    @Test
    void overviewWithNoItemsReturnsEmptyArrayAndProfile() throws Exception {
        when(mallService.getOverview(USER_ID))
                .thenReturn(new MallOverviewResponse(new MallProfileResponse(0, 0, 0), List.of()));

        mockMvc.perform(get("/api/mall/overview")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.points").value(0))
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void redeemReturns201WithNewProfileAndSnapshot() throws Exception {
        when(mallService.redeem(USER_ID, ITEM_ID)).thenReturn(new RedemptionResultResponse(
                new MallProfileResponse(34800, 1800, 12600),
                redeemedGift()));

        mockMvc.perform(post("/api/mall/items/" + ITEM_ID + "/redemptions")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.profile.points").value(34800))
                .andExpect(jsonPath("$.profile.todayEarned").value(1800))
                .andExpect(jsonPath("$.redemption.id").value("a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d"))
                .andExpect(jsonPath("$.redemption.itemId").value(ITEM_ID))
                .andExpect(jsonPath("$.redemption.name").value("补签卡"))
                .andExpect(jsonPath("$.redemption.emoji").value("🎟️"))
                .andExpect(jsonPath("$.redemption.tone").value("peach"))
                .andExpect(jsonPath("$.redemption.points").value(2000))
                .andExpect(jsonPath("$.redemption.redeemedAt").value("2026-11-26T05:00:00.000Z"))
                .andExpect(jsonPath("$.redemption.userId").doesNotExist())
                .andExpect(jsonPath("$.redemption.user_id").doesNotExist());
    }

    @Test
    void redeemMissingItemReturns404() throws Exception {
        when(mallService.redeem(USER_ID, ITEM_ID))
                .thenThrow(new BusinessException(ErrorCode.MALL_ITEM_NOT_FOUND, "礼品不存在"));

        mockMvc.perform(post("/api/mall/items/" + ITEM_ID + "/redemptions")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("MALL_ITEM_NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value("礼品不存在"));
    }

    @Test
    void redeemInsufficientPointsReturns409() throws Exception {
        when(mallService.redeem(USER_ID, ITEM_ID))
                .thenThrow(new BusinessException(ErrorCode.INSUFFICIENT_POINTS, "积分不足"));

        mockMvc.perform(post("/api/mall/items/" + ITEM_ID + "/redemptions")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INSUFFICIENT_POINTS"))
                .andExpect(jsonPath("$.error.message").value("积分不足"));
    }

    @Test
    void redeemWithoutTokenReturns401() throws Exception {
        mockMvc.perform(post("/api/mall/items/" + ITEM_ID + "/redemptions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void redemptionsReturnsCurrentUsersGifts() throws Exception {
        when(mallService.listRedemptions(USER_ID)).thenReturn(List.of(redeemedGift()));

        mockMvc.perform(get("/api/mall/redemptions")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d"))
                .andExpect(jsonPath("$[0].itemId").value(ITEM_ID))
                .andExpect(jsonPath("$[0].name").value("补签卡"))
                .andExpect(jsonPath("$[0].emoji").value("🎟️"))
                .andExpect(jsonPath("$[0].tone").value("peach"))
                .andExpect(jsonPath("$[0].points").value(2000))
                .andExpect(jsonPath("$[0].redeemedAt").value("2026-11-26T05:00:00.000Z"))
                .andExpect(jsonPath("$[0].userId").doesNotExist())
                .andExpect(jsonPath("$[0].user_id").doesNotExist());
    }

    @Test
    void redemptionsReturnsEmptyArray() throws Exception {
        when(mallService.listRedemptions(USER_ID)).thenReturn(List.of());

        mockMvc.perform(get("/api/mall/redemptions")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void redemptionsWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/mall/redemptions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        verify(mallService, never()).listRedemptions(any());
    }

    private String bearerToken() {
        return "Bearer " + tokenProvider.issueToken(USER_ID, Set.of("USER"));
    }

    private RedeemedGiftResponse redeemedGift() {
        return new RedeemedGiftResponse(
                "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d",
                ITEM_ID,
                "补签卡",
                "🎟️",
                "peach",
                2000,
                REDEEMED_AT);
    }
}
