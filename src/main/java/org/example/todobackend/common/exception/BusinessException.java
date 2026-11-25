package org.example.todobackend.common.exception;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 业务异常。
 *
 * <p>由 Service 层抛出，由 {@link GlobalExceptionHandler} 统一转换为接口错误响应。</p>
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Map<String, String> fields;

    public BusinessException(ErrorCode errorCode, String message) {
        this(errorCode, message, Map.of());
    }

    public BusinessException(ErrorCode errorCode, String message, Map<String, String> fields) {
        super(message);
        this.errorCode = errorCode;
        this.fields = fields == null || fields.isEmpty()
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public Map<String, String> getFields() {
        return fields;
    }
}
