package org.example.todobackend.module.task.constant;

import java.util.Set;

/**
 * 任务模块常量。
 */
public final class TaskConstants {

    public static final String DEFAULT_ICON_TONE = "neutral";

    public static final Set<String> TIME_TYPES = Set.of(
            "anytime", "morning", "afternoon", "evening");

    public static final Set<String> ICON_TONES = Set.of(
            "morning", "afternoon", "evening", "anytime", "neutral");

    public static final int TITLE_MAX_CODE_POINTS = 200;
    public static final int EMOJI_MAX_CODE_POINTS = 32;
    public static final int NOTES_MAX_CODE_POINTS = 2000;
    public static final int DURATION_MIN_MINUTES = 1;
    public static final int DURATION_MAX_MINUTES = 5999;

    private TaskConstants() {
    }
}
