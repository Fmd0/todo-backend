package org.example.todobackend.module.user.constant;

import java.util.Set;

public final class UserConstants {

    public static final String DEFAULT_NICKNAME = "小章鱼";

    public static final String DEFAULT_AVATAR_ID = "octopus";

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
