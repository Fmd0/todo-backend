package org.example.todobackend.common.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ErrorResponse {

    private ErrorBody error;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ErrorBody {

        private String code;

        private String message;

        @JsonInclude(JsonInclude.Include.NON_EMPTY)
        private Map<String, String> fields;
    }

    public static ErrorResponse of(ErrorCode errorCode, String message) {
        return new ErrorResponse(new ErrorBody(errorCode.code(), message, null));
    }

    public static ErrorResponse of(ErrorCode errorCode, String message, Map<String, String> fields) {
        return new ErrorResponse(new ErrorBody(errorCode.code(), message, fields));
    }
}
