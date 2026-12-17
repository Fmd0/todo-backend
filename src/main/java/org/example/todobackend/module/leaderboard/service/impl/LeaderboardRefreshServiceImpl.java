package org.example.todobackend.module.leaderboard.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.module.leaderboard.dto.LeaderboardMetadata;
import org.example.todobackend.module.leaderboard.mapper.LeaderboardAggregate;
import org.example.todobackend.module.leaderboard.mapper.LeaderboardMapper;
import org.example.todobackend.module.leaderboard.service.LeaderboardPeriod;
import org.example.todobackend.module.leaderboard.service.LeaderboardRefreshService;
import org.example.todobackend.module.leaderboard.service.LeaderboardScore;
import org.example.todobackend.module.leaderboard.service.LeaderboardWindow;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
public class LeaderboardRefreshServiceImpl implements LeaderboardRefreshService {

    private static final DefaultRedisScript<Long> REPLACE_SCRIPT = new DefaultRedisScript<>(
        "if redis.call('exists', KEYS[1]) == 0 or redis.call('exists', KEYS[2]) == 0 then return 0 end " + "redis.call('rename', KEYS[1], KEYS[3]) " + "redis.call('rename', KEYS[2], KEYS[4]) return 1",
        Long.class);

    private static final DefaultRedisScript<Long> CLEAR_SCRIPT = new DefaultRedisScript<>(
        "redis.call('unlink', KEYS[1], KEYS[2]) return 1", Long.class);

    private final LeaderboardMapper leaderboardMapper;

    private final StringRedisTemplate redisTemplate;

    private final ObjectMapper objectMapper;

    private final Clock clock;

    public LeaderboardRefreshServiceImpl(LeaderboardMapper leaderboardMapper, StringRedisTemplate redisTemplate,
                                         ObjectMapper objectMapper, Clock clock) {
        this.leaderboardMapper = leaderboardMapper;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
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
        try {
            List<CachedUser> users = loadUsers(window);
            if (users.isEmpty()) {
                clear(window);
                log.info("leaderboard refreshed empty, period={}, window={}", period.value(), window.getKeySuffix());
                return;
            }
            replace(window, users);
            log.info("leaderboard refreshed, period={}, window={}, participants={}", period.value(),
                     window.getKeySuffix(), users.size());
        } catch (Exception exception) {
            log.error("leaderboard refresh failed, period={}, window={}", period.value(), window.getKeySuffix(),
                      exception);
        }
    }

    private List<CachedUser> loadUsers(LeaderboardWindow window) {
        List<LeaderboardAggregate> rows = leaderboardMapper.aggregate(window.getStartUtc(), window.getEndUtc());
        long windowSeconds = Duration.between(window.getStartUtc(), window.getEndUtc()).getSeconds();
        List<CachedUser> users = new ArrayList<>();
        for (LeaderboardAggregate row : rows) {
            if (!StringUtils.hasText(row.getNickname()) || !StringUtils.hasText(row.getAvatarId())) {
                log.warn("leaderboard aggregate metadata missing, userId={}", row.getUserId());
                continue;
            }
            try {
                String metadata = objectMapper.writeValueAsString(
                    new LeaderboardMetadata(row.getNickname(), row.getAvatarId()));
                long tieOffsetSeconds = row.getTieAt() == null
                    ? windowSeconds
                    : Duration.between(window.getStartUtc(), row.getTieAt()).getSeconds();
                long score = LeaderboardScore.encode(row.getFocusSeconds(), windowSeconds, tieOffsetSeconds);
                users.add(new CachedUser(row.getUserId(), score, metadata));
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
                redisTemplate.opsForZSet().add(tempZset, user.getUserId(), user.getScore());
                redisTemplate.opsForHash().put(tempMeta, user.getUserId(), user.getMetadata());
            }
            Boolean zsetTtlSet = redisTemplate.expire(tempZset, window.getTtl());
            Boolean metaTtlSet = redisTemplate.expire(tempMeta, window.getTtl());
            if (!Boolean.TRUE.equals(zsetTtlSet) || !Boolean.TRUE.equals(metaTtlSet)) {
                throw new IllegalStateException("leaderboard temporary keys TTL not set");
            }
            Long replaced = redisTemplate.execute(REPLACE_SCRIPT,
                                                  List.of(tempZset, tempMeta, window.zsetKey(), window.metaKey()));
            if (replaced == null || replaced != 1L) {
                throw new IllegalStateException("leaderboard atomic replace failed");
            }
        } finally {
            redisTemplate.unlink(List.of(tempZset, tempMeta));
        }
    }

    private void clear(LeaderboardWindow window) {
        redisTemplate.execute(CLEAR_SCRIPT, List.of(window.zsetKey(), window.metaKey()));
    }

    @Getter
    @AllArgsConstructor
    private static class CachedUser {

        private final String userId;

        private final long score;

        private final String metadata;
    }
}
