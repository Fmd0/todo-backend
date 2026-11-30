package org.example.todobackend.module.user.constant;

import java.util.Set;

/**
 * 用户模块常量。
 */
public final class UserConstants {

    /**
     * 注册时的默认昵称。
     */
    public static final String DEFAULT_NICKNAME = "小章鱼";

    /**
     * 注册时的默认头像 ID。
     */
    public static final String DEFAULT_AVATAR_ID = "octopus";

    /**
     * 允许的 8 个预置头像 ID。
     */
    public static final Set<String> AVATAR_IDS = Set.of("octopus", "fox", "whale", "cat", "rabbit", "sunflower",
                                                        "penguin", "moon");

    public static final int USERNAME_MIN_CODE_POINTS = 2;

    public static final int USERNAME_MAX_CODE_POINTS = 32;

    public static final int PASSWORD_MIN_CODE_POINTS = 6;

    public static final int PASSWORD_MAX_CODE_POINTS = 64;

    public static final int NICKNAME_MAX_CODE_POINTS = 16;

    private UserConstants() {
    }
}
