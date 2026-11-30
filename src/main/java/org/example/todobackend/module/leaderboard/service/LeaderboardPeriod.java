package org.example.todobackend.module.leaderboard.service;

import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 排行榜周期。周期固定按 Asia/Shanghai 计算。
 */
public enum LeaderboardPeriod {

    DAILY("daily", "leaderboard:daily"),
    WEEKLY("weekly", "leaderboard:weekly");

    private final String value;
    private final String keyPrefix;

    LeaderboardPeriod(String value, String keyPrefix) {
        this.value = value;
        this.keyPrefix = keyPrefix;
    }

    public String value() {
        return value;
    }

    public String zsetKey(String suffix) {
        return keyPrefix + ":zset:" + suffix;
    }

    public String metaKey(String suffix) {
        return keyPrefix + ":meta:" + suffix;
    }

    public static LeaderboardPeriod parse(String raw) {
        if (raw != null) {
            for (LeaderboardPeriod period : values()) {
                if (period.value.equals(raw)) {
                    return period;
                }
            }
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("period", "period 必须是 daily 或 weekly");
        throw new BusinessException(ErrorCode.VALIDATION_ERROR, "period 必须是 daily 或 weekly", fields);
    }
}
