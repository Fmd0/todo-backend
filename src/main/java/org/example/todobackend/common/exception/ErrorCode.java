package org.example.todobackend.common.exception;

import org.springframework.http.HttpStatus;

/**
 * 项目对外暴露的错误码。
 *
 * <p>错误码字符串是接口契约的一部分，前端会依赖其做分支处理，禁止随意改名。</p>
 */
public enum ErrorCode {

    /**
     * 请求体不是合法的 JSON 对象。
     */
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "请求格式不正确"),

    /**
     * 登录凭证错误，不区分用户名不存在还是密码错误。
     */
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "用户名或密码错误"),

    /**
     * 访问令牌缺失、无效、过期或对应用户不存在。
     */
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "登录已失效，请重新登录"),

    /**
     * 已认证但无访问权限，本期没有角色模型，仅作为框架兜底。
     */
    FORBIDDEN(HttpStatus.FORBIDDEN, "FORBIDDEN", "没有访问权限"),

    /**
     * 接口不存在，属于框架级兜底。
     */
    NOT_FOUND(HttpStatus.NOT_FOUND, "NOT_FOUND", "接口不存在"),

    /**
     * 任务不存在，或任务不属于当前用户。
     */
    TASK_NOT_FOUND(HttpStatus.NOT_FOUND, "TASK_NOT_FOUND", "任务不存在"),

    /**
     * 商城礼品不存在或已被删除。
     */
    MALL_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "MALL_ITEM_NOT_FOUND", "礼品不存在"),

    /**
     * 当前用户积分不足。
     */
    INSUFFICIENT_POINTS(HttpStatus.CONFLICT, "INSUFFICIENT_POINTS", "积分不足"),

    /**
     * 专注会话不存在或不属于当前用户。
     */
    FOCUS_SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "FOCUS_SESSION_NOT_FOUND", "专注会话不存在"),

    /**
     * 开始专注时活跃指针冲突。
     */
    FOCUS_SESSION_CONFLICT(HttpStatus.CONFLICT, "FOCUS_SESSION_CONFLICT", "专注会话冲突，请重试"),

    /**
     * 开始任务专注时任务已完成或剩余时长为 0。
     */
    TASK_ALREADY_COMPLETED(HttpStatus.CONFLICT, "TASK_ALREADY_COMPLETED", "任务已完成或剩余时长为 0"),

    /**
     * 完成专注时累计时长未达到容差。
     */
    FOCUS_NOT_COMPLETE(HttpStatus.CONFLICT, "FOCUS_NOT_COMPLETE", "专注时间未完成，请继续专注"),

    /**
     * 对非运行会话调用完成。
     */
    FOCUS_NOT_RUNNING(HttpStatus.CONFLICT, "FOCUS_NOT_RUNNING", "专注会话不在运行中"),

    /**
     * 排行榜 Redis 不可用。
     */
    LEADERBOARD_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "LEADERBOARD_UNAVAILABLE", "排行榜暂不可用，请稍后重试"),

    /**
     * HTTP 方法不支持，属于框架级兜底。
     */
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "请求方法不支持"),

    /**
     * 注册用户名已被占用。
     */
    USERNAME_TAKEN(HttpStatus.CONFLICT, "USERNAME_TAKEN", "该用户名已被注册"),

    /**
     * 字段校验失败。
     */
    VALIDATION_ERROR(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "请求参数校验失败"),

    /**
     * 未预期异常。
     */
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
