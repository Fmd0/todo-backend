package org.example.todobackend.module.leaderboard.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.leaderboard.dto.LeaderboardEntry;
import org.example.todobackend.module.leaderboard.dto.LeaderboardResponse;
import org.example.todobackend.module.leaderboard.service.impl.LeaderboardServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.DefaultTypedTuple;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeaderboardServiceImplTest {

    private static final String USER_ID = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d";
    private static final String DAILY_KEY = "leaderboard:daily:zset:2026-11-27";
    private static final String DAILY_META = "leaderboard:daily:meta:2026-11-27";
    private static final Instant NOW = Instant.parse("2026-11-27T13:30:00Z");

    private static final long DAILY_WINDOW_SECONDS = 86_400L;

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ZSetOperations<String, String> zSet;
    @Mock
    private HashOperations<String, Object, Object> hash;

    private LeaderboardServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new LeaderboardServiceImpl(redisTemplate, new ObjectMapper(),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void returnsTopTenCurrentUserAndPreviousFromRedisOnly() {
        when(redisTemplate.opsForZSet()).thenReturn(zSet);
        when(redisTemplate.opsForHash()).thenReturn(hash);
        when(zSet.zCard(DAILY_KEY)).thenReturn(12L);
        LinkedHashSet<ZSetOperations.TypedTuple<String>> top = new LinkedHashSet<>(List.of(
                tuple("u1", score(300)), tuple("u2", score(200)), tuple("u3", score(100))));
        when(zSet.reverseRangeWithScores(DAILY_KEY, 0L, 9L)).thenReturn(top);
        when(zSet.reverseRank(DAILY_KEY, USER_ID)).thenReturn(11L);
        when(zSet.reverseRange(DAILY_KEY, 10L, 10L)).thenReturn(Set.of("u5"));
        when(zSet.score(DAILY_KEY, USER_ID)).thenReturn(score(60));
        when(zSet.score(DAILY_KEY, "u5")).thenReturn(score(80));
        Map<String, String> metadata = Map.of(
                "u1", json("甲", "fox"),
                "u2", json("乙", "cat"),
                "u3", json("丙", "dog"),
                USER_ID, json("我", "octopus"),
                "u5", json("前一名", "penguin"));
        when(hash.multiGet(eq(DAILY_META), anyList())).thenAnswer(invocation -> {
            List<Object> ids = invocation.getArgument(1);
            List<Object> values = new ArrayList<>();
            ids.forEach(id -> values.add(metadata.get((String) id)));
            return values;
        });

        LeaderboardResponse response = service.get(USER_ID, "daily");

        assertThat(response.getPeriod()).isEqualTo("daily");
        assertThat(response.getPeriodLabel()).isEqualTo("11月27日 星期五");
        assertThat(response.getParticipantCount()).isEqualTo(12);
        assertThat(response.getEntries()).hasSize(3);
        assertThat(response.getEntries().get(0))
                .isEqualTo(new LeaderboardEntry("u1", 1, "甲", "fox", 300, 5, false));
        assertThat(response.getEntries().get(1))
                .isEqualTo(new LeaderboardEntry("u2", 2, "乙", "cat", 200, 3, false));
        assertThat(response.getCurrentUserEntry())
                .isEqualTo(new LeaderboardEntry(USER_ID, 12, "我", "octopus", 60, 1, true));
        assertThat(response.getCurrentUserPreviousEntry())
                .isEqualTo(new LeaderboardEntry("u5", 11, "前一名", "penguin", 80, 1, false));
        verify(zSet, never()).add(anyString(), anyString(), org.mockito.ArgumentMatchers.anyDouble());
        verify(hash, never()).put(anyString(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void currentUserInTopTenIsHighlightedAndHasPrevious() {
        when(redisTemplate.opsForZSet()).thenReturn(zSet);
        when(redisTemplate.opsForHash()).thenReturn(hash);
        when(zSet.zCard(DAILY_KEY)).thenReturn(3L);
        LinkedHashSet<ZSetOperations.TypedTuple<String>> top = new LinkedHashSet<>(List.of(
                tuple("u1", score(300)), tuple(USER_ID, score(200)), tuple("u3", score(100))));
        when(zSet.reverseRangeWithScores(DAILY_KEY, 0L, 9L)).thenReturn(top);
        when(zSet.reverseRank(DAILY_KEY, USER_ID)).thenReturn(1L);
        when(zSet.reverseRange(DAILY_KEY, 0L, 0L)).thenReturn(Set.of("u1"));
        when(zSet.score(DAILY_KEY, USER_ID)).thenReturn(score(200));
        when(zSet.score(DAILY_KEY, "u1")).thenReturn(score(300));
        Map<String, String> metadata = Map.of(
                "u1", json("甲", "fox"),
                "u3", json("丙", "dog"),
                USER_ID, json("我", "octopus"));
        when(hash.multiGet(eq(DAILY_META), anyList())).thenAnswer(invocation -> {
            List<Object> ids = invocation.getArgument(1);
            List<Object> values = new ArrayList<>();
            ids.forEach(id -> values.add(metadata.get((String) id)));
            return values;
        });

        LeaderboardResponse response = service.get(USER_ID, "daily");

        assertThat(response.getEntries()).hasSize(3);
        assertThat(response.getEntries().get(1).isCurrentUser()).isTrue();
        assertThat(response.getCurrentUserEntry().getRank()).isEqualTo(2);
        assertThat(response.getCurrentUserPreviousEntry().getRank()).isEqualTo(1);
        assertThat(response.getCurrentUserPreviousEntry().getUserId()).isEqualTo("u1");
    }

    @Test
    void missingZsetReturnsEmptyBoardWithoutRedisWrites() {
        when(redisTemplate.opsForZSet()).thenReturn(zSet);
        when(zSet.zCard(DAILY_KEY)).thenReturn(0L);

        LeaderboardResponse response = service.get(USER_ID, "daily");

        assertThat(response.getEntries()).isEmpty();
        assertThat(response.getParticipantCount()).isZero();
        assertThat(response.getCurrentUserEntry()).isNull();
        assertThat(response.getCurrentUserPreviousEntry()).isNull();
        verify(zSet, never()).reverseRangeWithScores(anyString(), org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong());
        verify(zSet, never()).add(anyString(), anyString(), org.mockito.ArgumentMatchers.anyDouble());
    }

    @Test
    void metadataMissingSkipsEntryAndCurrentUser() {
        when(redisTemplate.opsForZSet()).thenReturn(zSet);
        when(redisTemplate.opsForHash()).thenReturn(hash);
        when(zSet.zCard(DAILY_KEY)).thenReturn(2L);
        LinkedHashSet<ZSetOperations.TypedTuple<String>> top = new LinkedHashSet<>(List.of(
                tuple("u1", score(300)), tuple("u2", score(200))));
        when(zSet.reverseRangeWithScores(DAILY_KEY, 0L, 9L)).thenReturn(top);
        when(zSet.reverseRank(DAILY_KEY, USER_ID)).thenReturn(null);
        when(hash.multiGet(eq(DAILY_META), anyList())).thenReturn(Arrays.asList(json("甲", "fox"), null));

        LeaderboardResponse response = service.get(USER_ID, "daily");

        assertThat(response.getEntries()).hasSize(1);
        assertThat(response.getEntries().get(0).getUserId()).isEqualTo("u1");
        assertThat(response.getCurrentUserEntry()).isNull();
        assertThat(response.getParticipantCount()).isEqualTo(2);
    }

    @Test
    void invalidPeriodReturns422BeforeRedis() {
        assertThatThrownBy(() -> service.get(USER_ID, "monthly"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
        verify(redisTemplate, never()).opsForZSet();
    }

    @Test
    void redisFailureReturns503() {
        when(redisTemplate.opsForZSet()).thenReturn(zSet);
        when(zSet.zCard(DAILY_KEY)).thenThrow(new RedisConnectionFailureException("down"));

        assertThatThrownBy(() -> service.get(USER_ID, "daily"))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.LEADERBOARD_UNAVAILABLE);
                    assertThat(exception.getMessage()).isEqualTo("排行榜暂不可用，请稍后重试");
                });
    }

    @Test
    void weeklyEmptyUsesWeeklyKeyAndLabel() {
        when(redisTemplate.opsForZSet()).thenReturn(zSet);
        when(zSet.zCard("leaderboard:weekly:zset:2026-11-23")).thenReturn(0L);

        LeaderboardResponse response = service.get(USER_ID, "weekly");

        assertThat(response.getPeriod()).isEqualTo("weekly");
        assertThat(response.getPeriodLabel()).isEqualTo("11月23日 - 11月29日");
        assertThat(response.getEntries()).isEmpty();
    }

    private ZSetOperations.TypedTuple<String> tuple(String userId, double score) {
        return new DefaultTypedTuple<>(userId, score);
    }

    private double score(long focusSeconds) {
        // 读取测试只关心专注秒数还原；次排序部分取窗口结束时间，编码为 0。
        return (double) LeaderboardScore.encode(focusSeconds, DAILY_WINDOW_SECONDS, DAILY_WINDOW_SECONDS);
    }

    private String json(String nickname, String avatarId) {
        return "{\"nickname\":\"" + nickname + "\",\"avatarId\":\"" + avatarId + "\"}";
    }
}
