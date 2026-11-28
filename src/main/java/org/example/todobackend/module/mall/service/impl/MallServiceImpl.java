package org.example.todobackend.module.mall.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.mall.constant.MallConstants;
import org.example.todobackend.module.mall.convert.MallItemConverter;
import org.example.todobackend.module.mall.convert.RedeemedGiftConverter;
import org.example.todobackend.module.mall.dto.MallItemResponse;
import org.example.todobackend.module.mall.dto.MallOverviewResponse;
import org.example.todobackend.module.mall.dto.MallProfileResponse;
import org.example.todobackend.module.mall.dto.RedeemedGiftResponse;
import org.example.todobackend.module.mall.dto.RedemptionResultResponse;
import org.example.todobackend.module.mall.entity.MallItem;
import org.example.todobackend.module.mall.entity.PointTransaction;
import org.example.todobackend.module.mall.entity.RedeemedGift;
import org.example.todobackend.module.mall.mapper.MallItemMapper;
import org.example.todobackend.module.mall.mapper.PointTransactionMapper;
import org.example.todobackend.module.mall.mapper.RedeemedGiftMapper;
import org.example.todobackend.module.mall.service.MallService;
import org.example.todobackend.module.user.service.UserService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;

/**
 * 积分商城业务实现。
 *
 * <p>积分以流水为唯一事实来源；兑换在同一事务内锁定用户行、校验余额、写快照和扣减流水。
 * 今日/本周获得按 Asia/Shanghai 自然日/自然周统计，只计入正向 focus_reward。</p>
 */
@Slf4j
@Service
public class MallServiceImpl implements MallService {

    private static final String ITEM_NOT_FOUND_MESSAGE = "礼品不存在";
    private static final String INSUFFICIENT_POINTS_MESSAGE = "积分不足";
    private static final String UNAUTHORIZED_MESSAGE = "登录已失效，请重新登录";

    private final MallItemMapper mallItemMapper;
    private final PointTransactionMapper pointTransactionMapper;
    private final RedeemedGiftMapper redeemedGiftMapper;
    private final MallItemConverter mallItemConverter;
    private final RedeemedGiftConverter redeemedGiftConverter;
    private final UserService userService;
    private final Clock clock;

    public MallServiceImpl(MallItemMapper mallItemMapper,
                           PointTransactionMapper pointTransactionMapper,
                           RedeemedGiftMapper redeemedGiftMapper,
                           MallItemConverter mallItemConverter,
                           RedeemedGiftConverter redeemedGiftConverter,
                           UserService userService,
                           Clock clock) {
        this.mallItemMapper = mallItemMapper;
        this.pointTransactionMapper = pointTransactionMapper;
        this.redeemedGiftMapper = redeemedGiftMapper;
        this.mallItemConverter = mallItemConverter;
        this.redeemedGiftConverter = redeemedGiftConverter;
        this.userService = userService;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public boolean addFocusReward(String userId,
                                  long amount,
                                  String sessionId,
                                  String sourceEventId,
                                  LocalDateTime createdAt) {
        if (amount <= 0) {
            throw new IllegalArgumentException("focus reward amount must be positive");
        }
        userService.lockUser(userId);
        PointTransaction transaction = new PointTransaction();
        transaction.setId(UUID.randomUUID().toString());
        transaction.setUserId(userId);
        transaction.setAmount(amount);
        transaction.setReason(MallConstants.REASON_FOCUS_REWARD);
        transaction.setReferenceId(sessionId);
        transaction.setSourceEventId(sourceEventId);
        transaction.setNote(null);
        transaction.setCreatedAt(createdAt);
        try {
            return pointTransactionMapper.insert(transaction) == 1;
        } catch (DuplicateKeyException exception) {
            return false;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public MallOverviewResponse getOverview(String userId) {
        requireUser(userId);
        MallProfileResponse profile = buildProfile(userId);
        List<MallItem> items = mallItemMapper.selectList(Wrappers.<MallItem>lambdaQuery()
                .orderByAsc(MallItem::getPoints)
                .orderByAsc(MallItem::getId));
        List<MallItemResponse> itemResponses = items.stream()
                .map(mallItemConverter::toResponse)
                .toList();
        return new MallOverviewResponse(profile, itemResponses);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public RedemptionResultResponse redeem(String userId, String itemId) {
        // 锁定用户行，使同一用户的兑换串行化，防止并发透支。
        userService.lockUser(userId);
        if (itemId == null || itemId.isEmpty()) {
            throw itemNotFound();
        }
        MallItem item = mallItemMapper.selectByIdForUpdate(itemId);
        if (item == null) {
            throw itemNotFound();
        }

        long balance = currentPoints(userId);
        if (balance < item.getPoints()) {
            throw insufficientPoints();
        }

        LocalDateTime redeemedAt = now();
        RedeemedGift redeemedGift = new RedeemedGift();
        redeemedGift.setId(UUID.randomUUID().toString());
        redeemedGift.setUserId(userId);
        redeemedGift.setItemId(item.getId());
        redeemedGift.setItemName(item.getName());
        redeemedGift.setItemEmoji(item.getEmoji());
        redeemedGift.setItemTone(item.getTone());
        redeemedGift.setPointsSpent(item.getPoints());
        redeemedGift.setRedeemedAt(redeemedAt);

        int redeemedRows = redeemedGiftMapper.insert(redeemedGift);
        if (redeemedRows != 1) {
            throw internalError();
        }

        PointTransaction transaction = new PointTransaction();
        transaction.setId(UUID.randomUUID().toString());
        transaction.setUserId(userId);
        transaction.setAmount(-(long) item.getPoints());
        transaction.setReason(MallConstants.REASON_REDEEM);
        transaction.setReferenceId(redeemedGift.getId());
        transaction.setNote(null);
        transaction.setCreatedAt(redeemedAt);

        int transactionRows = pointTransactionMapper.insert(transaction);
        if (transactionRows != 1) {
            throw internalError();
        }

        MallProfileResponse profile = buildProfile(userId);
        log.info("gift redeemed, userId={}, itemId={}, redemptionId={}",
                userId, item.getId(), redeemedGift.getId());
        return new RedemptionResultResponse(profile, redeemedGiftConverter.toResponse(redeemedGift));
    }

    @Override
    @Transactional(readOnly = true)
    public List<RedeemedGiftResponse> listRedemptions(String userId) {
        requireUser(userId);
        List<RedeemedGift> gifts = redeemedGiftMapper.selectList(Wrappers.<RedeemedGift>lambdaQuery()
                .eq(RedeemedGift::getUserId, userId)
                .orderByDesc(RedeemedGift::getRedeemedAt)
                .orderByDesc(RedeemedGift::getId));
        return gifts.stream()
                .map(redeemedGiftConverter::toResponse)
                .toList();
    }

    private MallProfileResponse buildProfile(String userId) {
        long points = currentPoints(userId);
        TimeRange today = todayRange();
        TimeRange week = weekRange();
        long todayEarned = focusRewardSum(userId, today);
        long weekEarned = focusRewardSum(userId, week);
        return new MallProfileResponse(points, todayEarned, weekEarned);
    }

    private long currentPoints(String userId) {
        Long sum = pointTransactionMapper.sumPoints(userId);
        long points = sum == null ? 0L : sum;
        if (points < 0) {
            // 出现负余额属于数据错误，不能继续展示或参与兑换。
            throw internalError();
        }
        return points;
    }

    private long focusRewardSum(String userId, TimeRange range) {
        Long sum = pointTransactionMapper.sumFocusReward(userId, range.start(), range.end());
        return sum == null ? 0L : sum;
    }

    /**
     * 上海自然日 [今天 00:00, 明天 00:00)，转换为 UTC 时间列比较。
     */
    private TimeRange todayRange() {
        LocalDate today = shanghaiNow().toLocalDate();
        Instant start = today.atStartOfDay(MallConstants.MALL_ZONE).toInstant();
        Instant end = today.plusDays(1).atStartOfDay(MallConstants.MALL_ZONE).toInstant();
        return new TimeRange(toUtc(start), toUtc(end));
    }

    /**
     * 上海自然周 [本周一 00:00, 下周一 00:00)，转换为 UTC 时间列比较。
     */
    private TimeRange weekRange() {
        LocalDate today = shanghaiNow().toLocalDate();
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Instant start = monday.atStartOfDay(MallConstants.MALL_ZONE).toInstant();
        Instant end = monday.plusWeeks(1).atStartOfDay(MallConstants.MALL_ZONE).toInstant();
        return new TimeRange(toUtc(start), toUtc(end));
    }

    private ZonedDateTime shanghaiNow() {
        return ZonedDateTime.now(clock).withZoneSameInstant(MallConstants.MALL_ZONE);
    }

    private LocalDateTime toUtc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
    }

    private void requireUser(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, UNAUTHORIZED_MESSAGE);
        }
        userService.getCurrentUser(userId);
    }

    private BusinessException itemNotFound() {
        return new BusinessException(ErrorCode.MALL_ITEM_NOT_FOUND, ITEM_NOT_FOUND_MESSAGE);
    }

    private BusinessException insufficientPoints() {
        return new BusinessException(ErrorCode.INSUFFICIENT_POINTS, INSUFFICIENT_POINTS_MESSAGE);
    }

    private BusinessException internalError() {
        return new BusinessException(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.message());
    }

    private record TimeRange(LocalDateTime start, LocalDateTime end) {
    }
}
