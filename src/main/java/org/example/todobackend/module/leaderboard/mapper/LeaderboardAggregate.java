package org.example.todobackend.module.leaderboard.mapper;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LeaderboardAggregate {

    private String userId;

    private long focusSeconds;

    private String nickname;

    private String avatarId;
}
