package org.example.todobackend.module.leaderboard.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.leaderboard.dto.LeaderboardEntry;
import org.example.todobackend.module.leaderboard.dto.LeaderboardMetadata;
import org.example.todobackend.module.leaderboard.dto.LeaderboardResponse;
import org.example.todobackend.module.leaderboard.service.LeaderboardPeriod;
import org.example.todobackend.module.leaderboard.service.LeaderboardService;
import org.example.todobackend.module.leaderboard.service.LeaderboardWindow;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 排行榜查询实现；所有数据来自 Redis，读请求不访问 users 表。
 */
@Slf4j
@Service
public class LeaderboardServiceImpl implements LeaderboardService {

    private static final int TOP_SIZE = 10;
    private static final long SECONDS_PER_MINUTE = 60L;
    private static final String UNAVAILABLE_MESSAGE = "排行榜暂不可用，请稍后重试";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public LeaderboardServiceImpl(StringRedisTemplate redisTemplate,
                                  ObjectMapper objectMapper,
                                  Clock clock) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    public LeaderboardResponse get(String userId, String periodValue) {
        LeaderboardPeriod period = LeaderboardPeriod.parse(periodValue);
        LeaderboardWindow window = LeaderboardWindow.of(period, clock.instant());
        try {
            return read(userId, window);
        } catch (DataAccessException exception) {
            log.error("leaderboard redis read failed, period={}, key={}",
                    period.value(), window.zsetKey(), exception);
            throw new BusinessException(ErrorCode.LEADERBOARD_UNAVAILABLE, UNAVAILABLE_MESSAGE);
        }
    }

    private LeaderboardResponse read(String userId, LeaderboardWindow window) {
        ZSetOperations<String, String> zSet = redisTemplate.opsForZSet();
        String zsetKey = window.zsetKey();
        String metaKey = window.metaKey();
        Long total = zSet.zCard(zsetKey);
        if (total == null || total == 0) {
            return empty(window);
        }

        Set<ZSetOperations.TypedTuple<String>> top =
                zSet.reverseRangeWithScores(zsetKey, 0, TOP_SIZE - 1L);
        List<ZSetOperations.TypedTuple<String>> topList = top == null
                ? List.of() : new ArrayList<>(top);
        Long rankZero = zSet.reverseRank(zsetKey, userId);
        int currentRank = rankZero == null ? 0 : Math.toIntExact(rankZero) + 1;

        String previousUserId = null;
        if (currentRank > 1) {
            Set<String> previous = zSet.reverseRange(
                    zsetKey, currentRank - 2L, currentRank - 2L);
            previousUserId = previous == null || previous.isEmpty()
                    ? null : previous.iterator().next();
        }

        List<String> metadataIds = new ArrayList<>();
        topList.forEach(tuple -> metadataIds.add(tuple.getValue()));
        if (currentRank > 0) {
            metadataIds.add(userId);
        }
        if (previousUserId != null) {
            metadataIds.add(previousUserId);
        }
        Map<String, LeaderboardMetadata> metadata = loadMetadata(metaKey, metadataIds);

        List<LeaderboardEntry> entries = buildEntries(topList, userId, metadata);
        LeaderboardEntry current = currentRank > 0
                ? entry(userId, currentRank, zSet.score(zsetKey, userId), metadata.get(userId), true)
                : null;
        LeaderboardEntry previous = previousUserId == null
                ? null
                : entry(previousUserId, currentRank - 1,
                        zSet.score(zsetKey, previousUserId), metadata.get(previousUserId), false);
        return new LeaderboardResponse(window.period().value(), window.periodLabel(),
                Math.toIntExact(total), entries, current, previous);
    }

    private List<LeaderboardEntry> buildEntries(List<ZSetOperations.TypedTuple<String>> top,
                                                String currentUserId,
                                                Map<String, LeaderboardMetadata> metadata) {
        List<LeaderboardEntry> entries = new ArrayList<>();
        int rank = 1;
        for (ZSetOperations.TypedTuple<String> tuple : top) {
            LeaderboardMetadata meta = metadata.get(tuple.getValue());
            if (meta == null) {
                log.warn("leaderboard metadata missing, userId={}", tuple.getValue());
            } else {
                entries.add(entry(tuple.getValue(), rank, tuple.getScore(), meta,
                        tuple.getValue().equals(currentUserId)));
            }
            rank++;
        }
        return entries;
    }

    private Map<String, LeaderboardMetadata> loadMetadata(String metaKey, List<String> ids) {
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        List<String> uniqueIds = new ArrayList<>(new LinkedHashSet<>(ids));
        HashOperations<String, Object, Object> hash = redisTemplate.opsForHash();
        List<Object> values = hash.multiGet(metaKey, new ArrayList<Object>(uniqueIds));
        if (values == null) {
            return Collections.emptyMap();
        }
        Map<String, LeaderboardMetadata> metadata = new LinkedHashMap<>();
        for (int i = 0; i < uniqueIds.size() && i < values.size(); i++) {
            Object value = values.get(i);
            if (!(value instanceof String json) || !StringUtils.hasText(json)) {
                continue;
            }
            try {
                LeaderboardMetadata parsed = objectMapper.readValue(json, LeaderboardMetadata.class);
                if (parsed != null && StringUtils.hasText(parsed.nickname())
                        && StringUtils.hasText(parsed.avatarId())) {
                    metadata.put(uniqueIds.get(i), parsed);
                }
            } catch (JsonProcessingException exception) {
                log.warn("leaderboard metadata parse failed, userId={}", uniqueIds.get(i));
            }
        }
        return metadata;
    }

    private LeaderboardEntry entry(String userId,
                                   int rank,
                                   Double score,
                                   LeaderboardMetadata metadata,
                                   boolean currentUser) {
        if (metadata == null) {
            return null;
        }
        long seconds = score == null ? 0L : score.longValue();
        return new LeaderboardEntry(userId, rank, metadata.nickname(), metadata.avatarId(),
                seconds, seconds / SECONDS_PER_MINUTE, currentUser);
    }

    private LeaderboardResponse empty(LeaderboardWindow window) {
        return new LeaderboardResponse(window.period().value(), window.periodLabel(),
                0, List.of(), null, null);
    }
}
