package org.example.todobackend.module.focus.reward;

import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.module.focus.entity.UserFocusDaily;
import org.example.todobackend.module.focus.entity.UserFocusStreak;
import org.example.todobackend.module.focus.mapper.UserFocusDailyMapper;
import org.example.todobackend.module.focus.mapper.UserFocusStreakMapper;
import org.example.todobackend.module.focus.outbox.FocusSettledEvent;
import org.example.todobackend.module.mall.service.MallService;
import org.example.todobackend.module.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/**
 * 专注奖励消费者事务：积分流水、每日汇总、连续天数同事务提交。
 */
@Slf4j
@Service
public class FocusRewardConsumerService {

    private static final long POINTS_PER_SECOND = 10L;
    private static final int STREAK_TARGET_SECONDS = 120;
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final MallService mallService;
    private final UserService userService;
    private final UserFocusDailyMapper dailyMapper;
    private final UserFocusStreakMapper streakMapper;
    private final Clock clock;

    public FocusRewardConsumerService(MallService mallService,
                                      UserService userService,
                                      UserFocusDailyMapper dailyMapper,
                                      UserFocusStreakMapper streakMapper,
                                      Clock clock) {
        this.mallService = mallService;
        this.userService = userService;
        this.dailyMapper = dailyMapper;
        this.streakMapper = streakMapper;
        this.clock = clock;
    }

    @Transactional(rollbackFor = Exception.class)
    public void handle(FocusSettledEvent event) {
        if (event == null || event.deltaSeconds() <= 0) {
            return;
        }
        userService.lockUser(event.userId());
        long amount = Math.multiplyExact((long) event.deltaSeconds(), POINTS_PER_SECOND);
        boolean inserted = mallService.addFocusReward(
                event.userId(), amount, event.sessionId(), event.eventId(),
                LocalDateTime.ofInstant(event.settledAt(), ZoneOffset.UTC));
        if (!inserted) {
            log.info("focus reward duplicate ignored, eventId={}", event.eventId());
            return;
        }

        LocalDate focusDate = event.settledAt().atZone(ZONE).toLocalDate();
        LocalDateTime settledUtc = LocalDateTime.ofInstant(event.settledAt(), ZoneOffset.UTC);
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
                .truncatedTo(ChronoUnit.MILLIS);
        boolean newlyQualified = updateDaily(event.userId(), focusDate,
                event.deltaSeconds(), settledUtc, now);
        if (newlyQualified) {
            updateStreak(event.userId(), focusDate, now);
        }
    }

    private boolean updateDaily(String userId,
                                LocalDate focusDate,
                                int deltaSeconds,
                                LocalDateTime settledUtc,
                                LocalDateTime now) {
        UserFocusDaily daily = dailyMapper.selectForUpdate(userId, focusDate);
        if (daily == null) {
            long seconds = deltaSeconds;
            boolean qualified = seconds >= STREAK_TARGET_SECONDS;
            daily = new UserFocusDaily();
            daily.setUserId(userId);
            daily.setFocusDate(focusDate);
            daily.setFocusSeconds(seconds);
            daily.setQualified(qualified);
            daily.setQualifiedAt(qualified ? settledUtc : null);
            daily.setUpdatedAt(now);
            if (dailyMapper.insert(daily) != 1) {
                throw new IllegalStateException("user focus daily insert failed");
            }
            return qualified;
        }

        long seconds = daily.getFocusSeconds() + deltaSeconds;
        boolean newlyQualified = !daily.isQualified() && seconds >= STREAK_TARGET_SECONDS;
        daily.setFocusSeconds(seconds);
        if (newlyQualified) {
            daily.setQualified(true);
            daily.setQualifiedAt(settledUtc);
        }
        daily.setUpdatedAt(now);
        if (dailyMapper.update(daily) != 1) {
            throw new IllegalStateException("user focus daily update failed");
        }
        return newlyQualified;
    }

    private void updateStreak(String userId, LocalDate focusDate, LocalDateTime now) {
        UserFocusStreak streak = streakMapper.selectForUpdate(userId);
        if (streak == null) {
            UserFocusStreak created = new UserFocusStreak();
            created.setUserId(userId);
            created.setCurrentStreakDays(1);
            created.setLastQualifiedDate(focusDate);
            created.setUpdatedAt(now);
            if (streakMapper.insert(created) != 1) {
                throw new IllegalStateException("user focus streak insert failed");
            }
            return;
        }

        LocalDate last = streak.getLastQualifiedDate();
        if (last != null && focusDate.isBefore(last)) {
            log.warn("focus streak out-of-order event ignored, userId={}, date={}, last={}",
                    userId, focusDate, last);
            return;
        }
        if (last != null && last.equals(focusDate)) {
            log.warn("focus streak duplicate qualification ignored, userId={}, date={}",
                    userId, focusDate);
            return;
        }
        int next = last != null && last.equals(focusDate.minusDays(1))
                ? streak.getCurrentStreakDays() + 1 : 1;
        streak.setCurrentStreakDays(next);
        streak.setLastQualifiedDate(focusDate);
        streak.setUpdatedAt(now);
        if (streakMapper.update(streak) != 1) {
            throw new IllegalStateException("user focus streak update failed");
        }
    }
}
