package org.example.todobackend.module.mall.constant;

import java.time.ZoneId;
import java.util.Set;

/**
 * 积分商城常量。
 */
public final class MallConstants {

    /**
     * 今日/本周获得按上海自然日、自然周统计。
     */
    public static final ZoneId MALL_ZONE = ZoneId.of("Asia/Shanghai");

    public static final String REASON_FOCUS_REWARD = "focus_reward";

    public static final String REASON_REDEEM = "redeem";

    public static final String REASON_ADMIN_ADJUSTMENT = "admin_adjustment";

    public static final Set<String> TONES = Set.of("peach", "sky", "lilac", "lime", "sand", "stone");

    public static final int ITEM_ID_MAX_LENGTH = 64;

    public static final int ITEM_NAME_MAX_CODE_POINTS = 50;

    public static final int ITEM_DESCRIPTION_MAX_CODE_POINTS = 200;

    public static final int ITEM_EMOJI_MAX_CODE_POINTS = 32;

    public static final int ITEM_TAG_MAX_CODE_POINTS = 20;

    public static final int TRANSACTION_NOTE_MAX_CODE_POINTS = 200;

    private MallConstants() {
    }
}
