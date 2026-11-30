package org.example.todobackend.module.leaderboard.mapper;

import lombok.Getter;
import lombok.Setter;

/**
 * 排行榜数据库聚合行。
 */
@Getter
@Setter
public class LeaderboardAggregate {

    private String userId;

    private long focusSeconds;

    private String nickname;

    private String avatarId;
}
