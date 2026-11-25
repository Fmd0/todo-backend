package org.example.todobackend.common.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

/**
 * 统一错误响应体。
 *
 * <p>只包含 {@code error} 一个顶层字段，{@code fields} 仅在字段级校验失败时出现。</p>
 *
 * @param error 错误详情
 */
public record ErrorResponse(ErrorBody error) {

    /**
     * 错误详情。
     *
     * @param code    稳定的机器可读错误码
     * @param message 可直接展示给用户的中文提示
     * @param fields  字段名到中文提示的映射，非字段级错误时为 {@code null}
     */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record ErrorBody(
            String code,
            String message,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, String> fields) {
    }

    public static ErrorResponse of(ErrorCode errorCode, String message) {
        return new ErrorResponse(new ErrorBody(errorCode.code(), message, null));
    }

    public static ErrorResponse of(ErrorCode errorCode, String message, Map<String, String> fields) {
        return new ErrorResponse(new ErrorBody(errorCode.code(), message, fields));
    }
}
