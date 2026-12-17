package org.example.todobackend.module.leaderboard.service;

/**
 * 排行榜 Redis ZSet 分值编码。
 * <p>
 * 分值同时承载两个排序维度：主排序为周期内累计专注秒数（降序），次排序为同分时的达成时间（升序，先达成者优先）。
 * 编码公式为 {@code focusSeconds * SCORE_SCALE + (windowSeconds - tieOffsetSeconds)}；
 * 同分时达成时间越早，tieOffsetSeconds 越小，分值越大。
 * <p>
 * 时间按秒编码；秒级时间仍相同则由 Redis ZSet 的同分 member 字典序决定。
 */
public final class LeaderboardScore {

    /**
     * 一秒对应的分值。必须大于最长排行榜窗口的秒数（周榜 604800）。
     */
    private static final long SCORE_SCALE = 1_000_000L;

    /**
     * Redis ZSet 分值为 double，超过 2^53 后整数精度会丢失，因此限制可编码的专注秒数。
     */
    private static final long MAX_FOCUS_SECONDS = (1L << 53) / SCORE_SCALE;

    private LeaderboardScore() {
    }

    /**
     * 编码排行榜复合分值。
     *
     * @param focusSeconds     周期内累计专注秒数
     * @param windowSeconds    排行榜周期总秒数（日榜 86400，周榜 604800）
     * @param tieOffsetSeconds 达成时间相对周期起点的偏移秒数，超出窗口范围时会被裁剪
     * @return Redis ZSet 分值
     */
    public static long encode(long focusSeconds, long windowSeconds, long tieOffsetSeconds) {
        if (windowSeconds <= 0 || windowSeconds >= SCORE_SCALE) {
            throw new IllegalArgumentException("leaderboard window out of score encoding range");
        }
        if (focusSeconds < 0 || focusSeconds > MAX_FOCUS_SECONDS) {
            throw new IllegalArgumentException("focus seconds out of score encoding range");
        }
        long clampedOffset = Math.max(0L, Math.min(windowSeconds, tieOffsetSeconds));
        return focusSeconds * SCORE_SCALE + (windowSeconds - clampedOffset);
    }

    /**
     * 从 ZSet 复合分值还原累计专注秒数。
     *
     * @param score Redis ZSet 分值
     * @return 累计专注秒数
     */
    public static long focusSeconds(double score) {
        return ((long) score) / SCORE_SCALE;
    }
}
