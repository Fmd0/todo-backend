package org.example.todobackend.module.leaderboard.mapper;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class LeaderboardAggregate {

    private String userId;

    private long focusSeconds;

    /**
     * 周期内最后一段有效会话的结束或心跳时间，用于同分时按达成时间排序。
     */
    private LocalDateTime tieAt;

    private String nickname;

    private String avatarId;
}
