package org.example.todobackend.module.focus.scheduler;

import org.example.todobackend.module.focus.mapper.FocusSessionMapper;
import org.example.todobackend.module.focus.redis.FocusRedisLock;
import org.example.todobackend.module.focus.service.FocusTimeoutService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FocusTimeoutScannerTest {

    @Mock
    private FocusSessionMapper focusSessionMapper;
    @Mock
    private FocusTimeoutService focusTimeoutService;
    @Mock
    private FocusRedisLock focusRedisLock;

    private FocusTimeoutScanner scanner;

    @BeforeEach
    void setUp() {
        scanner = new FocusTimeoutScanner(
                focusSessionMapper,
                focusTimeoutService,
                focusRedisLock,
                Clock.fixed(Instant.parse("2026-11-27T05:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void skipsRoundWhenLockNotAcquired() {
        when(focusRedisLock.tryLock(anyString(), anyString(), any())).thenReturn(false);

        scanner.scan();

        verify(focusSessionMapper, never()).selectTimedOutSessionIds(any(), anyInt());
        verify(focusTimeoutService, never()).timeoutIfStale(anyString(), any());
        verify(focusRedisLock, never()).unlock(anyString(), anyString());
    }

    @Test
    void processesEachCandidateAndAlwaysReleasesLock() {
        when(focusRedisLock.tryLock(anyString(), anyString(), any())).thenReturn(true);
        when(focusSessionMapper.selectTimedOutSessionIds(any(), anyInt()))
                .thenReturn(List.of("session-1", "session-2"));
        when(focusTimeoutService.timeoutIfStale(anyString(), any())).thenReturn(true);

        scanner.scan();

        verify(focusTimeoutService, times(2)).timeoutIfStale(anyString(), any());
        verify(focusRedisLock).unlock(anyString(), anyString());
    }

    @Test
    void oneFailedSessionDoesNotStopTheRound() {
        when(focusRedisLock.tryLock(anyString(), anyString(), any())).thenReturn(true);
        when(focusSessionMapper.selectTimedOutSessionIds(any(), anyInt()))
                .thenReturn(List.of("session-1", "session-2"));
        when(focusTimeoutService.timeoutIfStale(eq("session-1"), any()))
                .thenThrow(new RuntimeException("boom"));
        when(focusTimeoutService.timeoutIfStale(eq("session-2"), any())).thenReturn(true);

        scanner.scan();

        verify(focusTimeoutService).timeoutIfStale(eq("session-2"), any());
        verify(focusRedisLock).unlock(anyString(), anyString());
    }
}
