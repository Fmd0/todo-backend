package org.example.todobackend.module.task.validation;

import org.example.todobackend.module.task.constant.TaskConstants;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 任务字段规则。
 *
 * <p>长度按 Unicode 码点计算；标题和备注去除首尾空白。可选字段的空串按「清空」处理：
 * emoji/notes 落库为 NULL，iconTone 回落为 neutral。</p>
 */
public final class TaskFieldRules {

    public static final String TITLE_REQUIRED = "任务标题不能为空";

    public static final String TITLE_TOO_LONG = "任务标题最多 200 个字符";

    public static final String DURATION_REQUIRED = "请输入专注时长";

    public static final String DURATION_RANGE = "专注时长必须在 1 到 5999 分钟之间";

    public static final String TIME_TYPE_REQUIRED = "请选择任务时间段";

    public static final String TIME_TYPE_INVALID = "任务时间段不合法";

    public static final String DATE_REQUIRED = "请选择任务日期";

    public static final String DATE_INVALID = "任务日期格式不正确";

    public static final String EMOJI_TOO_LONG = "任务图标最多 32 个字符";

    public static final String ICON_TONE_INVALID = "任务图标背景不合法";

    public static final String NOTES_TOO_LONG = "备注最多 2000 个字符";

    private static final Pattern DATE_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    private TaskFieldRules() {
    }

    /**
     * 校验并规范化标题：去除首尾空白，长度 1–200 个码点。
     */
    public static String title(String raw, Map<String, String> errors) {
        if (raw == null) {
            errors.put("title", TITLE_REQUIRED);
            return null;
        }
        String value = raw.strip();
        if (value.isEmpty()) {
            errors.put("title", TITLE_REQUIRED);
            return null;
        }
        if (value.codePointCount(0, value.length()) > TaskConstants.TITLE_MAX_CODE_POINTS) {
            errors.put("title", TITLE_TOO_LONG);
            return null;
        }
        return value;
    }

    /**
     * 校验计划专注时长：1–5999 分钟的整数。
     */
    public static Integer durationMinutes(Integer raw, Map<String, String> errors) {
        if (raw == null) {
            errors.put("durationMinutes", DURATION_REQUIRED);
            return null;
        }
        if (raw < TaskConstants.DURATION_MIN_MINUTES || raw > TaskConstants.DURATION_MAX_MINUTES) {
            errors.put("durationMinutes", DURATION_RANGE);
            return null;
        }
        return raw;
    }

    /**
     * 校验时间段枚举。
     */
    public static String timeType(String raw, Map<String, String> errors) {
        if (raw == null || raw.isEmpty()) {
            errors.put("timeType", TIME_TYPE_REQUIRED);
            return null;
        }
        if (!TaskConstants.TIME_TYPES.contains(raw)) {
            errors.put("timeType", TIME_TYPE_INVALID);
            return null;
        }
        return raw;
    }

    /**
     * 校验并解析归属日期，返回纯日历日；不做时区换算。
     */
    public static LocalDate date(String raw, Map<String, String> errors) {
        if (raw == null || raw.isEmpty()) {
            errors.put("date", DATE_REQUIRED);
            return null;
        }
        if (!DATE_PATTERN.matcher(raw).matches()) {
            errors.put("date", DATE_INVALID);
            return null;
        }
        try {
            return LocalDate.parse(raw);
        } catch (DateTimeParseException exception) {
            errors.put("date", DATE_INVALID);
            return null;
        }
    }

    /**
     * 校验可选 emoji；空串视为未提供，返回 null。
     */
    public static String emoji(String raw, Map<String, String> errors) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        if (raw.codePointCount(0, raw.length()) > TaskConstants.EMOJI_MAX_CODE_POINTS) {
            errors.put("emoji", EMOJI_TOO_LONG);
            return null;
        }
        return raw;
    }

    /**
     * 校验图标背景；缺省、null、空串统一回落为 neutral。
     */
    public static String iconTone(String raw, Map<String, String> errors) {
        if (raw == null || raw.isEmpty()) {
            return TaskConstants.DEFAULT_ICON_TONE;
        }
        if (!TaskConstants.ICON_TONES.contains(raw)) {
            errors.put("iconTone", ICON_TONE_INVALID);
            return null;
        }
        return raw;
    }

    /**
     * 校验可选备注；去除首尾空白，空串视为未提供并返回 null。
     */
    public static String notes(String raw, Map<String, String> errors) {
        if (raw == null) {
            return null;
        }
        String value = raw.strip();
        if (value.isEmpty()) {
            return null;
        }
        if (value.codePointCount(0, value.length()) > TaskConstants.NOTES_MAX_CODE_POINTS) {
            errors.put("notes", NOTES_TOO_LONG);
            return null;
        }
        return value;
    }
}
