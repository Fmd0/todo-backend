package org.example.todobackend.module.focus.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.example.todobackend.module.focus.entity.FocusSession;
import org.example.todobackend.module.focus.mapper.FocusSessionMapper;
import org.example.todobackend.module.focus.service.impl.FocusTimeoutServiceImpl;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FocusTimeoutServiceTest {

    private static final String SESSION_ID = "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d";
    private static final String USER_ID = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 27, 5, 0);

    @Mock
    private FocusSessionMapper focusSessionMapper;

    private FocusTimeoutServiceImpl timeoutService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), FocusSession.class);
    }

    @BeforeEach
    void setUp() {
        timeoutService = new FocusTimeoutServiceImpl(focusSessionMapper);
    }

    @Test
    @SuppressWarnings("unchecked")
    void staleRunningSessionBecomesPausedWithoutSettling() {
        FocusSession session = session("running", NOW.minusSeconds(21));
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        boolean changed = timeoutService.pauseIfStale(SESSION_ID, NOW);

        assertThat(changed).isTrue();
        ArgumentCaptor<Wrapper<FocusSession>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(focusSessionMapper).update(isNull(), captor.capture());
        LambdaUpdateWrapper<FocusSession> wrapper = (LambdaUpdateWrapper<FocusSession>) captor.getValue();
        assertThat(wrapper.getParamNameValuePairs()).containsValue("paused");
        assertThat(wrapper.getParamNameValuePairs()).containsValue(NOW);
        assertThat(wrapper.getSqlSet()).contains("status").contains("pause_started_at");
    }

    @Test
    void exactlyTwentySecondsIsNotStale() {
        FocusSession session = session("running", NOW.minusSeconds(20));
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        assertThat(timeoutService.pauseIfStale(SESSION_ID, NOW)).isFalse();
        verify(focusSessionMapper, never()).update(any(), any());
    }

    @Test
    void pausedSessionIsNeverScannedAgain() {
        FocusSession session = session("paused", NOW.minusSeconds(100));
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);

        assertThat(timeoutService.pauseIfStale(SESSION_ID, NOW)).isFalse();
        verify(focusSessionMapper, never()).update(any(), any());
    }

    @Test
    void terminalOrMissingSessionIsSkipped() {
        FocusSession session = session("terminated", NOW.minusSeconds(100));
        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(session);
        assertThat(timeoutService.pauseIfStale(SESSION_ID, NOW)).isFalse();

        when(focusSessionMapper.selectByIdForUpdate(SESSION_ID)).thenReturn(null);
        assertThat(timeoutService.pauseIfStale(SESSION_ID, NOW)).isFalse();
    }

    private FocusSession session(String status, LocalDateTime lastHeartbeat) {
        FocusSession session = new FocusSession();
        session.setId(SESSION_ID);
        session.setUserId(USER_ID);
        session.setStatus(status);
        session.setPlannedSeconds(600);
        session.setAccumulatedSeconds(100);
        session.setStartedAt(lastHeartbeat.minusSeconds(100));
        session.setLastResumeAt(lastHeartbeat);
        session.setLastHeartbeatAt(lastHeartbeat);
        session.setPauseStartedAt("paused".equals(status) ? lastHeartbeat : null);
        session.setEndedAt("terminated".equals(status) ? lastHeartbeat : null);
        session.setEndReason("terminated".equals(status) ? "user_terminated" : null);
        return session;
    }
}
