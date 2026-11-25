package org.example.todobackend.module.user.validation;

import org.example.todobackend.module.user.constant.UserConstants;

import java.util.Map;

/**
 * 用户字段规则。
 *
 * <p>所有长度都按 Unicode 码点计算，而不是 Java 的 UTF-16 char 数；用户名和昵称会先去除首尾空白，
 * 密码按原样处理。校验结果写入 {@code errors}，字段顺序保持稳定，便于前端展示第一条错误。</p>
 */
public final class UserFieldRules {

    public static final String USERNAME_REQUIRED = "请输入用户名";
    public static final String USERNAME_TOO_SHORT = "用户名至少需要 2 个字符";
    public static final String USERNAME_TOO_LONG = "用户名最多 32 个字符";
    public static final String USERNAME_INVALID_CHARS = "用户名不能包含空白或控制字符";
    public static final String USERNAME_FORMAT_INVALID = "用户名格式不正确";

    public static final String PASSWORD_REQUIRED = "请输入密码";
    public static final String PASSWORD_TOO_SHORT = "密码至少需要 6 位";
    public static final String PASSWORD_TOO_LONG = "密码最多 64 位";
    public static final String PASSWORD_INVALID_CHARS = "密码不能为空白字符或包含控制字符";
    public static final String PASSWORD_FORMAT_INVALID = "密码格式不正确";

    public static final String NICKNAME_REQUIRED = "昵称不能为空";
    public static final String NICKNAME_TOO_LONG = "昵称最多 16 个字符";
    public static final String NICKNAME_INVALID_CHARS = "昵称不能包含控制字符";
    public static final String NICKNAME_FORMAT_INVALID = "昵称格式不正确";

    public static final String AVATAR_NOT_FOUND = "头像不存在";

    private UserFieldRules() {
    }

    /**
     * 校验注册用户名，返回去除首尾空白后的值；非法时返回 {@code null} 并写入错误。
     */
    public static String registrationUsername(String raw, Map<String, String> errors) {
        String value = raw == null ? "" : raw.strip();
        if (value.isEmpty()) {
            errors.put("username", USERNAME_REQUIRED);
            return null;
        }
        int length = value.codePointCount(0, value.length());
        if (length < UserConstants.USERNAME_MIN_CODE_POINTS) {
            errors.put("username", USERNAME_TOO_SHORT);
            return null;
        }
        if (length > UserConstants.USERNAME_MAX_CODE_POINTS) {
            errors.put("username", USERNAME_TOO_LONG);
            return null;
        }
        if (containsWhitespaceOrControl(value)) {
            errors.put("username", USERNAME_INVALID_CHARS);
            return null;
        }
        return value;
    }

    /**
     * 校验注册密码，返回原始密码；非法时返回 {@code null} 并写入错误。
     */
    public static String registrationPassword(String raw, Map<String, String> errors) {
        if (raw == null || raw.isEmpty()) {
            errors.put("password", PASSWORD_REQUIRED);
            return null;
        }
        int length = raw.codePointCount(0, raw.length());
        if (length < UserConstants.PASSWORD_MIN_CODE_POINTS) {
            errors.put("password", PASSWORD_TOO_SHORT);
            return null;
        }
        if (length > UserConstants.PASSWORD_MAX_CODE_POINTS) {
            errors.put("password", PASSWORD_TOO_LONG);
            return null;
        }
        if (isAllWhitespace(raw) || containsControl(raw)) {
            errors.put("password", PASSWORD_INVALID_CHARS);
            return null;
        }
        return raw;
    }

    /**
     * 登录用户名只校验非空，不套用注册长度与字符规则。
     */
    public static String loginUsername(String raw, Map<String, String> errors) {
        String value = raw == null ? "" : raw.strip();
        if (value.isEmpty()) {
            errors.put("username", USERNAME_REQUIRED);
            return null;
        }
        return value;
    }

    /**
     * 登录密码只校验非空，按原样返回。
     */
    public static String loginPassword(String raw, Map<String, String> errors) {
        if (raw == null || raw.isEmpty()) {
            errors.put("password", PASSWORD_REQUIRED);
            return null;
        }
        return raw;
    }

    /**
     * 校验昵称，返回去除首尾空白后的值；非法时返回 {@code null} 并写入错误。
     */
    public static String nickname(String raw, Map<String, String> errors) {
        String value = raw == null ? "" : raw.strip();
        if (value.isEmpty()) {
            errors.put("nickname", NICKNAME_REQUIRED);
            return null;
        }
        if (value.codePointCount(0, value.length()) > UserConstants.NICKNAME_MAX_CODE_POINTS) {
            errors.put("nickname", NICKNAME_TOO_LONG);
            return null;
        }
        if (containsControl(value)) {
            errors.put("nickname", NICKNAME_INVALID_CHARS);
            return null;
        }
        return value;
    }

    /**
     * 校验头像 ID，必须严格等于 8 个预置值之一。
     */
    public static String avatarId(String raw, Map<String, String> errors) {
        if (raw == null || !UserConstants.AVATAR_IDS.contains(raw)) {
            errors.put("avatarId", AVATAR_NOT_FOUND);
            return null;
        }
        return raw;
    }

    public static boolean containsWhitespaceOrControl(String value) {
        return value.codePoints().anyMatch(codePoint ->
                Character.isWhitespace(codePoint)
                        || Character.isSpaceChar(codePoint)
                        || Character.isISOControl(codePoint));
    }

    public static boolean containsControl(String value) {
        return value.codePoints().anyMatch(Character::isISOControl);
    }

    public static boolean isAllWhitespace(String value) {
        return value.codePoints().allMatch(codePoint ->
                Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint));
    }
}
