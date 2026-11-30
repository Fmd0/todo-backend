package org.example.todobackend.module.leaderboard.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.todobackend.module.leaderboard.mapper.LeaderboardAggregate;
import org.example.todobackend.module.leaderboard.mapper.LeaderboardMapper;
import org.example.todobackend.module.leaderboard.service.impl.LeaderboardRefreshServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings("unchecked")
class LeaderboardRefreshServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-27T13:30:00Z");

    @Mock
    private LeaderboardMapper leaderboardMapper;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ZSetOperations<String, String> zSet;
    @Mock
    private HashOperations<String, Object, Object> hash;

    private LeaderboardRefreshServiceImpl refreshService;

    @BeforeEach
    void setUp() {
        refreshService = new LeaderboardRefreshServiceImpl(
                leaderboardMapper, redisTemplate, new ObjectMapper(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void refreshDailyWritesAllParticipantsAndAtomicallyReplaces() {
        when(leaderboardMapper.aggregate(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(aggregate("u1", 300, "甲", "fox"), aggregate("u2", 100, "乙", "cat")));
        when(redisTemplate.opsForZSet()).thenReturn(zSet);
        when(redisTemplate.opsForHash()).thenReturn(hash);
        when(redisTemplate.expire(anyString(), eq(Duration.ofDays(2)))).thenReturn(true);
        when(redisTemplate.execute(any(RedisScript.class), anyList())).thenReturn(1L);

        refreshService.refreshDaily();

        verify(zSet).add(anyString(), eq("u1"), eq(300.0));
        verify(zSet).add(anyString(), eq("u2"), eq(100.0));
        verify(hash).put(anyString(), eq("u1"), anyString());
        verify(hash).put(anyString(), eq("u2"), anyString());
        verify(redisTemplate, org.mockito.Mockito.times(2))
                .expire(anyString(), eq(Duration.ofDays(2)));
        verify(redisTemplate).execute(any(RedisScript.class), anyList());
        verify(redisTemplate).delete(anyList());
    }

    @Test
    void refreshEmptyClearsFormalKeysAndDoesNotWriteTemp() {
        when(leaderboardMapper.aggregate(any(), any())).thenReturn(List.of());
        when(redisTemplate.execute(any(RedisScript.class), anyList())).thenReturn(1L);

        refreshService.refreshDaily();

        verify(redisTemplate).execute(any(RedisScript.class), anyList());
        verify(redisTemplate, never()).opsForZSet();
    }

    @Test
    void databaseFailureKeepsOldCache() {
        when(leaderboardMapper.aggregate(any(), any())).thenThrow(new RuntimeException("db down"));

        refreshService.refreshWeekly();

        verify(redisTemplate, never()).execute(any(RedisScript.class), anyList());
    }

    @Test
    void metadataMissingUserIsSkippedButOthersAreCached() {
        when(leaderboardMapper.aggregate(any(), any())).thenReturn(List.of(
                aggregate("u1", 300, "甲", "fox"),
                aggregate("u2", 100, null, "cat")));
        when(redisTemplate.opsForZSet()).thenReturn(zSet);
        when(redisTemplate.opsForHash()).thenReturn(hash);
        when(redisTemplate.expire(anyString(), any(Duration.class))).thenReturn(true);
        when(redisTemplate.execute(any(RedisScript.class), anyList())).thenReturn(1L);

        refreshService.refreshDaily();

        verify(zSet).add(anyString(), eq("u1"), eq(300.0));
        verify(zSet, never()).add(anyString(), eq("u2"), anyDouble());
    }

    private LeaderboardAggregate aggregate(String userId, long seconds, String nickname, String avatarId) {
        LeaderboardAggregate aggregate = new LeaderboardAggregate();
        aggregate.setUserId(userId);
        aggregate.setFocusSeconds(seconds);
        aggregate.setNickname(nickname);
        aggregate.setAvatarId(avatarId);
        return aggregate;
    }
}
