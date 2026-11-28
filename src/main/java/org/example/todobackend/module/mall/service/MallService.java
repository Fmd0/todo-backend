package org.example.todobackend.module.mall.service;

import org.example.todobackend.module.mall.dto.MallOverviewResponse;
import org.example.todobackend.module.mall.dto.RedeemedGiftResponse;
import org.example.todobackend.module.mall.dto.RedemptionResultResponse;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 积分商城业务接口。
 */
public interface MallService {

    /**
     * 当前用户积分概况 + 全部礼品。
     */
    MallOverviewResponse getOverview(String userId);

    /**
     * 当前用户兑换一个礼品。
     */
    RedemptionResultResponse redeem(String userId, String itemId);

    /**
     * 当前用户的兑换记录，最新在前。
     */
    List<RedeemedGiftResponse> listRedemptions(String userId);

    /**
     * 在调用方事务内追加一条 focus_reward 流水；source_event_id 唯一冲突时返回 false。
     * 调用方必须已开启事务。
     */
    boolean addFocusReward(String userId,
                           long amount,
                           String sessionId,
                           String sourceEventId,
                           LocalDateTime createdAt);
}
