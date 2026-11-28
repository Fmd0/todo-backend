package org.example.todobackend.module.mall.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.mall.convert.MallItemConverter;
import org.example.todobackend.module.mall.convert.RedeemedGiftConverter;
import org.example.todobackend.module.mall.dto.MallOverviewResponse;
import org.example.todobackend.module.mall.dto.RedeemedGiftResponse;
import org.example.todobackend.module.mall.dto.RedemptionResultResponse;
import org.example.todobackend.module.mall.entity.MallItem;
import org.example.todobackend.module.mall.entity.PointTransaction;
import org.example.todobackend.module.mall.entity.RedeemedGift;
import org.example.todobackend.module.mall.mapper.MallItemMapper;
import org.example.todobackend.module.mall.mapper.PointTransactionMapper;
import org.example.todobackend.module.mall.mapper.RedeemedGiftMapper;
import org.example.todobackend.module.mall.service.impl.MallServiceImpl;
import org.example.todobackend.module.user.service.UserService;
import org.springframework.dao.DuplicateKeyException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MallServiceTest {

    private static final String USER_ID = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
    private static final String ITEM_ID = "makeup-card";
    private static final String REVERSED_ITEM_ID = "coffee-coupon";
    private static final Instant NOW = Instant.parse("2026-11-26T05:00:00Z");

    @Mock
    private MallItemMapper mallItemMapper;
    @Mock
    private PointTransactionMapper pointTransactionMapper;
    @Mock
    private RedeemedGiftMapper redeemedGiftMapper;
    @Mock
    private UserService userService;

    private MallServiceImpl mallService;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, MallItem.class);
        TableInfoHelper.initTableInfo(assistant, RedeemedGift.class);
        TableInfoHelper.initTableInfo(assistant, PointTransaction.class);
    }

    @BeforeEach
    void setUp() {
        MallItemConverter itemConverter = Mappers.getMapper(MallItemConverter.class);
        RedeemedGiftConverter giftConverter = Mappers.getMapper(RedeemedGiftConverter.class);
        mallService = new MallServiceImpl(
                mallItemMapper,
                pointTransactionMapper,
                redeemedGiftMapper,
                itemConverter,
                giftConverter,
                userService,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void overviewReturnsProfileAndItemsInMapperOrder() {
        when(pointTransactionMapper.sumPoints(USER_ID)).thenReturn(36800L);
        when(pointTransactionMapper.sumFocusReward(eq(USER_ID), any(), any())).thenReturn(1800L, 12600L);
        when(mallItemMapper.selectList(any())).thenReturn(List.of(
                mallItem(ITEM_ID, 2000, "限量"),
                mallItem(REVERSED_ITEM_ID, 500, null)));

        MallOverviewResponse response = mallService.getOverview(USER_ID);

        assertThat(response.profile().points()).isEqualTo(36800);
        assertThat(response.profile().todayEarned()).isEqualTo(1800);
        assertThat(response.profile().weekEarned()).isEqualTo(12600);
        assertThat(response.items()).hasSize(2);
        assertThat(response.items().get(0).id()).isEqualTo(ITEM_ID);
        assertThat(response.items().get(0).tag()).isEqualTo("限量");
        assertThat(response.items().get(1).tag()).isNull();
        verify(userService).getCurrentUser(USER_ID);
    }

    @Test
    void overviewUsesShanghaiNaturalDayAndWeekBoundaries() {
        when(pointTransactionMapper.sumPoints(USER_ID)).thenReturn(0L);
        when(pointTransactionMapper.sumFocusReward(eq(USER_ID), any(), any())).thenReturn(0L, 0L);
        when(mallItemMapper.selectList(any())).thenReturn(List.of());

        mallService.getOverview(USER_ID);

        ArgumentCaptor<LocalDateTime> startCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> endCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(pointTransactionMapper, times(2)).sumFocusReward(
                eq(USER_ID), startCaptor.capture(), endCaptor.capture());

        // 2026-11-26 13:00 Asia/Shanghai：今日 [11-25 16:00 UTC, 11-26 16:00 UTC)
        // 本周一 2026-11-23：周区间 [11-22 16:00 UTC, 11-29 16:00 UTC)
        assertThat(startCaptor.getAllValues()).containsExactly(
                LocalDateTime.of(2026, 11, 25, 16, 0),
                LocalDateTime.of(2026, 11, 22, 16, 0));
        assertThat(endCaptor.getAllValues()).containsExactly(
                LocalDateTime.of(2026, 11, 26, 16, 0),
                LocalDateTime.of(2026, 11, 29, 16, 0));
    }

    @Test
    void overviewReturnsEmptyItemsAndZeroProfileForNewUser() {
        when(pointTransactionMapper.sumPoints(USER_ID)).thenReturn(0L);
        when(pointTransactionMapper.sumFocusReward(eq(USER_ID), any(), any())).thenReturn(0L, 0L);
        when(mallItemMapper.selectList(any())).thenReturn(List.of());

        MallOverviewResponse response = mallService.getOverview(USER_ID);

        assertThat(response.profile().points()).isZero();
        assertThat(response.profile().todayEarned()).isZero();
        assertThat(response.profile().weekEarned()).isZero();
        assertThat(response.items()).isEmpty();
    }

    @Test
    void overviewRejectsNegativeBalance() {
        when(pointTransactionMapper.sumPoints(USER_ID)).thenReturn(-1L);

        assertThatThrownBy(() -> mallService.getOverview(USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INTERNAL_ERROR));

        verify(pointTransactionMapper, never()).sumFocusReward(any(), any(), any());
    }

    @Test
    void redeemWritesSnapshotAndNegativeTransaction() {
        MallItem item = mallItem(ITEM_ID, 2000, "限量");
        when(mallItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(item);
        when(pointTransactionMapper.sumPoints(USER_ID)).thenReturn(5000L, 3000L);
        when(pointTransactionMapper.sumFocusReward(eq(USER_ID), any(), any())).thenReturn(1800L, 12600L);
        when(redeemedGiftMapper.insert(any(RedeemedGift.class))).thenReturn(1);
        when(pointTransactionMapper.insert(any(PointTransaction.class))).thenReturn(1);

        RedemptionResultResponse response = mallService.redeem(USER_ID, ITEM_ID);

        assertThat(response.profile().points()).isEqualTo(3000);
        assertThat(response.profile().todayEarned()).isEqualTo(1800);
        assertThat(response.profile().weekEarned()).isEqualTo(12600);
        assertThat(response.redemption().itemId()).isEqualTo(ITEM_ID);
        assertThat(response.redemption().name()).isEqualTo("补签卡");
        assertThat(response.redemption().emoji()).isEqualTo("🎟️");
        assertThat(response.redemption().tone()).isEqualTo("peach");
        assertThat(response.redemption().points()).isEqualTo(2000);
        assertThat(response.redemption().redeemedAt()).isEqualTo(NOW);

        ArgumentCaptor<RedeemedGift> giftCaptor = ArgumentCaptor.forClass(RedeemedGift.class);
        verify(redeemedGiftMapper).insert(giftCaptor.capture());
        RedeemedGift gift = giftCaptor.getValue();
        assertThat(UUID.fromString(gift.getId()).version()).isEqualTo(4);
        assertThat(gift.getUserId()).isEqualTo(USER_ID);
        assertThat(gift.getItemId()).isEqualTo(ITEM_ID);
        assertThat(gift.getItemName()).isEqualTo("补签卡");
        assertThat(gift.getItemEmoji()).isEqualTo("🎟️");
        assertThat(gift.getItemTone()).isEqualTo("peach");
        assertThat(gift.getPointsSpent()).isEqualTo(2000);
        assertThat(gift.getRedeemedAt()).isEqualTo(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));

        ArgumentCaptor<PointTransaction> transactionCaptor = ArgumentCaptor.forClass(PointTransaction.class);
        verify(pointTransactionMapper).insert(transactionCaptor.capture());
        PointTransaction transaction = transactionCaptor.getValue();
        assertThat(transaction.getUserId()).isEqualTo(USER_ID);
        assertThat(transaction.getAmount()).isEqualTo(-2000L);
        assertThat(transaction.getReason()).isEqualTo("redeem");
        assertThat(transaction.getReferenceId()).isEqualTo(gift.getId());
        assertThat(transaction.getNote()).isNull();
        assertThat(transaction.getCreatedAt()).isEqualTo(gift.getRedeemedAt());
        verify(userService).lockUser(USER_ID);
    }

    @Test
    void redeemAllowsExactBalance() {
        when(mallItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(mallItem(ITEM_ID, 2000, null));
        when(pointTransactionMapper.sumPoints(USER_ID)).thenReturn(2000L, 0L);
        when(pointTransactionMapper.sumFocusReward(eq(USER_ID), any(), any())).thenReturn(0L, 0L);
        when(redeemedGiftMapper.insert(any(RedeemedGift.class))).thenReturn(1);
        when(pointTransactionMapper.insert(any(PointTransaction.class))).thenReturn(1);

        RedemptionResultResponse response = mallService.redeem(USER_ID, ITEM_ID);

        assertThat(response.profile().points()).isZero();
    }

    @Test
    void redeemRejectsInsufficientPointsWithoutWrites() {
        when(mallItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(mallItem(ITEM_ID, 2000, null));
        when(pointTransactionMapper.sumPoints(USER_ID)).thenReturn(1999L);

        assertThatThrownBy(() -> mallService.redeem(USER_ID, ITEM_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INSUFFICIENT_POINTS);
                    assertThat(exception.getErrorCode().status().value()).isEqualTo(409);
                });

        verify(redeemedGiftMapper, never()).insert(any(RedeemedGift.class));
        verify(pointTransactionMapper, never()).insert(any(PointTransaction.class));
    }

    @Test
    void redeemRejectsMissingItem() {
        when(mallItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(null);

        assertThatThrownBy(() -> mallService.redeem(USER_ID, ITEM_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.MALL_ITEM_NOT_FOUND);
                    assertThat(exception.getMessage()).isEqualTo("礼品不存在");
                });

        verify(pointTransactionMapper, never()).sumPoints(USER_ID);
        verify(redeemedGiftMapper, never()).insert(any(RedeemedGift.class));
    }

    @Test
    void redeemRejectsMissingUserBeforeReadingItem() {
        doThrow(new BusinessException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录"))
                .when(userService).lockUser(USER_ID);

        assertThatThrownBy(() -> mallService.redeem(USER_ID, ITEM_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

        verify(mallItemMapper, never()).selectByIdForUpdate(any());
    }

    @Test
    void redeemReturnsInternalErrorWhenSnapshotInsertFails() {
        when(mallItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(mallItem(ITEM_ID, 2000, null));
        when(pointTransactionMapper.sumPoints(USER_ID)).thenReturn(5000L);
        when(redeemedGiftMapper.insert(any(RedeemedGift.class))).thenReturn(0);

        assertThatThrownBy(() -> mallService.redeem(USER_ID, ITEM_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INTERNAL_ERROR));

        verify(pointTransactionMapper, never()).insert(any(PointTransaction.class));
    }

    @Test
    void redemptionsAreReturnedInMapperOrder() {
        when(redeemedGiftMapper.selectList(any())).thenReturn(List.of(
                redeemedGift("gift-1", "makeup-card", "补签卡", 2000, NOW),
                redeemedGift("gift-2", "coffee-coupon", "咖啡券", 500, NOW.minusSeconds(60))));

        List<RedeemedGiftResponse> response = mallService.listRedemptions(USER_ID);

        assertThat(response).hasSize(2);
        assertThat(response.get(0).id()).isEqualTo("gift-1");
        assertThat(response.get(0).name()).isEqualTo("补签卡");
        assertThat(response.get(0).points()).isEqualTo(2000);
        assertThat(response.get(1).id()).isEqualTo("gift-2");
        verify(userService).getCurrentUser(USER_ID);
    }

    @Test
    void redemptionsRejectMissingUser() {
        when(userService.getCurrentUser(USER_ID))
                .thenThrow(new BusinessException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录"));

        assertThatThrownBy(() -> mallService.listRedemptions(USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

        verify(redeemedGiftMapper, never()).selectList(any());
    }

    @Test
    void addFocusRewardWritesPositiveTransactionWithSourceEvent() {
        when(pointTransactionMapper.insert(any(PointTransaction.class))).thenReturn(1);
        LocalDateTime createdAt = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);

        boolean inserted = mallService.addFocusReward(
                USER_ID, 300, "session-1", "event-1", createdAt);

        assertThat(inserted).isTrue();
        ArgumentCaptor<PointTransaction> captor = ArgumentCaptor.forClass(PointTransaction.class);
        verify(pointTransactionMapper).insert(captor.capture());
        PointTransaction transaction = captor.getValue();
        assertThat(transaction.getUserId()).isEqualTo(USER_ID);
        assertThat(transaction.getAmount()).isEqualTo(300);
        assertThat(transaction.getReason()).isEqualTo("focus_reward");
        assertThat(transaction.getReferenceId()).isEqualTo("session-1");
        assertThat(transaction.getSourceEventId()).isEqualTo("event-1");
        assertThat(transaction.getCreatedAt()).isEqualTo(createdAt);
        verify(userService).lockUser(USER_ID);
    }

    @Test
    void addFocusRewardDuplicateSourceEventReturnsFalse() {
        when(pointTransactionMapper.insert(any(PointTransaction.class)))
                .thenThrow(new DuplicateKeyException("duplicate source event"));

        boolean inserted = mallService.addFocusReward(
                USER_ID, 300, "session-1", "event-1", LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));

        assertThat(inserted).isFalse();
    }

    @Test
    void addFocusRewardRejectsNonPositiveAmount() {
        assertThatThrownBy(() -> mallService.addFocusReward(
                USER_ID, 0, "session-1", "event-1", LocalDateTime.ofInstant(NOW, ZoneOffset.UTC)))
                .isInstanceOf(IllegalArgumentException.class);
        verify(userService, never()).lockUser(USER_ID);
    }

    private MallItem mallItem(String id, int points, String tag) {
        MallItem item = new MallItem();
        item.setId(id);
        item.setName("补签卡");
        item.setDescription("补回一次漏签，连续记录不断档");
        item.setEmoji("🎟️");
        item.setTone("peach");
        item.setPoints(points);
        item.setTag(tag);
        return item;
    }

    private RedeemedGift redeemedGift(String id,
                                      String itemId,
                                      String name,
                                      int points,
                                      Instant redeemedAt) {
        RedeemedGift gift = new RedeemedGift();
        gift.setId(id);
        gift.setUserId(USER_ID);
        gift.setItemId(itemId);
        gift.setItemName(name);
        gift.setItemEmoji("🎟️");
        gift.setItemTone("peach");
        gift.setPointsSpent(points);
        gift.setRedeemedAt(LocalDateTime.ofInstant(redeemedAt, ZoneOffset.UTC));
        return gift;
    }
}
