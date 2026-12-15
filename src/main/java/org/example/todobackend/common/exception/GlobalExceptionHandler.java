package org.example.todobackend.common.exception;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.common.web.TraceIdFilter;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String MALFORMED_MESSAGE = "请求格式不正确";

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusinessException(BusinessException exception) {
        ErrorCode errorCode = exception.getErrorCode();
        if (errorCode.status().is5xxServerError()) {
            log.error("business error, code={}, message={}", errorCode.code(), exception.getMessage());
        } else {
            log.warn("business error, code={}, message={}", errorCode.code(), exception.getMessage());
        }
        return build(errorCode, exception.getMessage(), exception.getFields());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleMethodArgumentNotValid(MethodArgumentNotValidException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (FieldError fieldError : exception.getBindingResult().getFieldErrors()) {
            fields.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        String message = fields.values().stream().findFirst().orElse(ErrorCode.VALIDATION_ERROR.message());
        return build(ErrorCode.VALIDATION_ERROR, message, fields);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        exception.getConstraintViolations().forEach(
            violation -> fields.putIfAbsent(leafField(violation.getPropertyPath().toString()), violation.getMessage()));
        String message = fields.values().stream().findFirst().orElse(ErrorCode.VALIDATION_ERROR.message());
        return build(ErrorCode.VALIDATION_ERROR, message, fields);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleNotReadable(HttpMessageNotReadableException exception) {
        Throwable cause = exception.getMostSpecificCause();
        if (cause instanceof MismatchedInputException mismatchedInput) {
            String field = firstFieldName(mismatchedInput);
            if (field != null) {
                String message = typeErrorMessage(field);
                Map<String, String> fields = new LinkedHashMap<>();
                fields.put(field, message);
                return build(ErrorCode.VALIDATION_ERROR, message, fields);
            }
        }
        if (cause instanceof JsonParseException) {
            return build(ErrorCode.MALFORMED_REQUEST, MALFORMED_MESSAGE, Map.of());
        }
        log.debug("request body is not readable, traceId={}", MDC.get(TraceIdFilter.TRACE_ID_MDC_KEY));
        return build(ErrorCode.MALFORMED_REQUEST, MALFORMED_MESSAGE, Map.of());
    }

    @ExceptionHandler(DateTimeParseException.class)
    public ResponseEntity<ErrorResponse> handleDateTimeParse(DateTimeParseException exception) {
        String message = "任务日期格式不正确";
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("date", message);
        return build(ErrorCode.VALIDATION_ERROR, message, fields);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException exception) {
        return build(ErrorCode.MALFORMED_REQUEST, MALFORMED_MESSAGE, Map.of());
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ErrorResponse> handleNotFound(Exception exception) {
        return build(ErrorCode.NOT_FOUND, ErrorCode.NOT_FOUND.message(), Map.of());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException exception) {
        return build(ErrorCode.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED.message(), Map.of());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException exception) {
        return build(ErrorCode.FORBIDDEN, ErrorCode.FORBIDDEN.message(), Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpectedException(Exception exception) {
        String traceId = MDC.get(TraceIdFilter.TRACE_ID_MDC_KEY);
        log.error("unexpected error, traceId={}", traceId, exception);
        return build(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.message(), Map.of());
    }

    private ResponseEntity<ErrorResponse> build(ErrorCode errorCode, String message, Map<String, String> fields) {
        ErrorResponse response = fields == null || fields.isEmpty() ? ErrorResponse.of(errorCode, message)
            : ErrorResponse.of(errorCode, message, fields);
        return ResponseEntity.status(errorCode.status()).contentType(MediaType.APPLICATION_JSON).body(response);
    }

    private String leafField(String path) {
        int index = path.lastIndexOf('.');
        return index < 0 ? path : path.substring(index + 1);
    }

    private String firstFieldName(MismatchedInputException exception) {
        return exception.getPath()
            .stream()
            .map(JsonMappingException.Reference::getFieldName)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);
    }

    private String typeErrorMessage(String field) {
        return switch (field) {
            case "username" -> "用户名格式不正确";
            case "password" -> "密码格式不正确";
            case "nickname" -> "昵称格式不正确";
            case "avatarId" -> "头像不存在";
            case "title" -> "任务标题格式不正确";
            case "durationMinutes" -> "专注时长必须是整数";
            case "timeType" -> "任务时间段不合法";
            case "date" -> "任务日期格式不正确";
            case "emoji" -> "任务图标格式不正确";
            case "iconTone" -> "任务图标背景不合法";
            case "notes" -> "备注格式不正确";
            case "taskId" -> "任务 ID 不合法";
            case "plannedSeconds" -> "计划时长必须是整数";
            default -> "字段格式不正确";
        };
    }
}
