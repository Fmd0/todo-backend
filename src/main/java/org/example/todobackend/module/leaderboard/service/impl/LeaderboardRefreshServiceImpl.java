package org.example.todobackend.module.leaderboard.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.module.leaderboard.dto.LeaderboardMetadata;
import org.example.todobackend.module.leaderboard.mapper.LeaderboardAggregate;
import org.example.todobackend.module.leaderboard.mapper.LeaderboardMapper;
import org.example.todobackend.module.leaderboard.redis.RedissonClientProvider;
import org.example.todobackend.module.leaderboard.service.LeaderboardPeriod;
import org.example.todobackend.module.leaderboard.service.LeaderboardRefreshService;
import org.example.todobackend.module.leaderboard.service.LeaderboardWindow;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 排行榜刷新实现：数据库聚合 → 临时 ZSet/Hash → Lua 原子替换正式 key。
 *
 * <p>日榜、周榜各自使用 Redisson 锁，互不阻塞；失败不会替换旧缓存。</p>
 */
@Slf4j
@Service
public class LeaderboardRefreshServiceImpl implements LeaderboardRefreshService {

    private static final long LOCK_LEASE_SECONDS = 120L;
    private static final DefaultRedisScript<Long> REPLACE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('exists', KEYS[1]) == 0 or redis.call('exists', KEYS[2]) == 0 then return 0 end "
                    + "redis.call('rename', KEYS[1], KEYS[3]) "
                    + "redis.call('rename', KEYS[2], KEYS[4]) return 1",
            Long.class);
    private static final DefaultRedisScript<Long> CLEAR_SCRIPT = new DefaultRedisScript<>(
            "redis.call('del', KEYS[1], KEYS[2]) return 1",
            Long.class);

    private final LeaderboardMapper leaderboardMapper;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final RedissonClientProvider redissonClientProvider;
    private final Clock clock;

    public LeaderboardRefreshServiceImpl(LeaderboardMapper leaderboardMapper,
                                         StringRedisTemplate redisTemplate,
                                         ObjectMapper objectMapper,
                                         RedissonClientProvider redissonClientProvider,
                                         Clock clock) {
        this.leaderboardMapper = leaderboardMapper;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.redissonClientProvider = redissonClientProvider;
        this.clock = clock;
    }

    @Override
    public void refreshDaily() {
        refresh(LeaderboardPeriod.DAILY);
    }

    @Override
    public void refreshWeekly() {
        refresh(LeaderboardPeriod.WEEKLY);
    }

    private void refresh(LeaderboardPeriod period) {
        LeaderboardWindow window = LeaderboardWindow.of(period, clock.instant());
        RLock lock = null;
        try {
            RedissonClient client = redissonClientProvider.get();
            lock = client.getLock(period.lockKey());
            if (!lock.tryLock(0, LOCK_LEASE_SECONDS, TimeUnit.SECONDS)) {
                log.debug("leaderboard refresh skipped, lock busy, period={}", period.value());
                return;
            }
            List<CachedUser> users = loadUsers(window);
            if (users.isEmpty()) {
                clear(window);
                log.info("leaderboard refreshed empty, period={}, window={}", period.value(), window.keySuffix());
                return;
            }
            replace(window, users);
            log.info("leaderboard refreshed, period={}, window={}, participants={}",
                    period.value(), window.keySuffix(), users.size());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("leaderboard refresh interrupted, period={}", period.value(), exception);
        } catch (Exception exception) {
            log.error("leaderboard refresh failed, period={}, window={}",
                    period.value(), window.keySuffix(), exception);
        } finally {
            unlock(lock);
        }
    }

    private List<CachedUser> loadUsers(LeaderboardWindow window) {
        List<LeaderboardAggregate> rows = leaderboardMapper.aggregate(window.startUtc(), window.endUtc());
        List<CachedUser> users = new ArrayList<>();
        for (LeaderboardAggregate row : rows) {
            if (!StringUtils.hasText(row.getNickname()) || !StringUtils.hasText(row.getAvatarId())) {
                log.warn("leaderboard aggregate metadata missing, userId={}", row.getUserId());
                continue;
            }
            try {
                String metadata = objectMapper.writeValueAsString(
                        new LeaderboardMetadata(row.getNickname(), row.getAvatarId()));
                users.add(new CachedUser(row.getUserId(), row.getFocusSeconds(), metadata));
            } catch (JsonProcessingException exception) {
                log.warn("leaderboard metadata serialize failed, userId={}", row.getUserId());
            }
        }
        return users;
    }

    private void replace(LeaderboardWindow window, List<CachedUser> users) {
        String token = UUID.randomUUID().toString().replace("-", "");
        String tempZset = window.zsetKey() + ":tmp:" + token;
        String tempMeta = window.metaKey() + ":tmp:" + token;
        try {
            for (CachedUser user : users) {
                redisTemplate.opsForZSet().add(tempZset, user.userId(), user.focusSeconds());
                redisTemplate.opsForHash().put(tempMeta, user.userId(), user.metadata());
            }
            Boolean zsetTtlSet = redisTemplate.expire(tempZset, window.ttl());
            Boolean metaTtlSet = redisTemplate.expire(tempMeta, window.ttl());
            if (!Boolean.TRUE.equals(zsetTtlSet) || !Boolean.TRUE.equals(metaTtlSet)) {
                throw new IllegalStateException("leaderboard temporary keys TTL not set");
            }
            Long replaced = redisTemplate.execute(REPLACE_SCRIPT,
                    List.of(tempZset, tempMeta, window.zsetKey(), window.metaKey()));
            if (replaced == null || replaced != 1L) {
                throw new IllegalStateException("leaderboard atomic replace failed");
            }
        } finally {
            redisTemplate.delete(List.of(tempZset, tempMeta));
        }
    }

    private void clear(LeaderboardWindow window) {
        redisTemplate.execute(CLEAR_SCRIPT, List.of(window.zsetKey(), window.metaKey()));
    }

    private void unlock(RLock lock) {
        if (lock != null) {
            try {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            } catch (RuntimeException exception) {
                log.warn("leaderboard lock unlock failed", exception);
            }
        }
    }

    private record CachedUser(String userId, long focusSeconds, String metadata) {
    }
}
