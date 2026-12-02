package org.example.todobackend.common.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "请求格式不正确"),

    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "用户名或密码错误"),

    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "登录已失效，请重新登录"),

    FORBIDDEN(HttpStatus.FORBIDDEN, "FORBIDDEN", "没有访问权限"),

    NOT_FOUND(HttpStatus.NOT_FOUND, "NOT_FOUND", "接口不存在"),

    TASK_NOT_FOUND(HttpStatus.NOT_FOUND, "TASK_NOT_FOUND", "任务不存在"),

    TASK_IN_ACTIVE_FOCUS(HttpStatus.CONFLICT, "TASK_IN_ACTIVE_FOCUS", "任务正在专注中，无法删除"),

    MALL_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "MALL_ITEM_NOT_FOUND", "礼品不存在"),

    INSUFFICIENT_POINTS(HttpStatus.CONFLICT, "INSUFFICIENT_POINTS", "积分不足"),

    FOCUS_SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "FOCUS_SESSION_NOT_FOUND", "专注会话不存在"),

    FOCUS_SESSION_CONFLICT(HttpStatus.CONFLICT, "FOCUS_SESSION_CONFLICT", "专注会话冲突，请重试"),

    TASK_ALREADY_COMPLETED(HttpStatus.CONFLICT, "TASK_ALREADY_COMPLETED", "任务已完成或剩余时长为 0"),

    FOCUS_NOT_COMPLETE(HttpStatus.CONFLICT, "FOCUS_NOT_COMPLETE", "专注时间未完成，请继续专注"),

    FOCUS_NOT_RUNNING(HttpStatus.CONFLICT, "FOCUS_NOT_RUNNING", "专注会话不在运行中"),

    LEADERBOARD_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "LEADERBOARD_UNAVAILABLE", "排行榜暂不可用，请稍后重试"),

    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "请求方法不支持"),

    USERNAME_TAKEN(HttpStatus.CONFLICT, "USERNAME_TAKEN", "该用户名已被注册"),

    VALIDATION_ERROR(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "请求参数校验失败"),

    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "服务器错误");

    private final HttpStatus status;

    private final String code;

    private final String message;

    ErrorCode(HttpStatus status, String code, String message) {
        this.status = status;
        this.code = code;
        this.message = message;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public String message() {
        return message;
    }
}
