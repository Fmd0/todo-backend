package org.example.todobackend.module.mall.service;

import org.example.todobackend.module.mall.dto.MallOverviewResponse;
import org.example.todobackend.module.mall.dto.RedeemedGiftResponse;
import org.example.todobackend.module.mall.dto.RedemptionResultResponse;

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
}
