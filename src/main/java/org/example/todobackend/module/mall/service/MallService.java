package org.example.todobackend.module.mall.service;

import org.example.todobackend.module.mall.dto.MallOverviewResponse;
import org.example.todobackend.module.mall.dto.RedeemedGiftResponse;
import org.example.todobackend.module.mall.dto.RedemptionResultResponse;

import java.time.LocalDateTime;
import java.util.List;

public interface MallService {

    MallOverviewResponse getOverview(String userId);

    RedemptionResultResponse redeem(String userId, String itemId);

    List<RedeemedGiftResponse> listRedemptions(String userId);

    boolean addFocusReward(String userId, long amount, String sessionId, String sourceEventId, LocalDateTime createdAt);
}
