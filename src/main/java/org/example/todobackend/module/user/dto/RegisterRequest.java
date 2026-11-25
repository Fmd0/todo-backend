package org.example.todobackend.module.user.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import org.example.todobackend.common.jackson.StrictStringDeserializer;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 注册请求。
 *
 * <p>只接收 {@code username} 与 {@code password}；其余字段由 Jackson 忽略。
 * {@code toString()} 不输出密码，避免请求对象被日志组件打印时泄露敏感信息。</p>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(name = "RegisterRequest", description = "注册请求")
public record RegisterRequest(

        @Schema(description = "登录用户名，2–32 个 Unicode 码点，不含空白或控制字符", example = "demo")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String username,

        @Schema(description = "密码，6–64 个 Unicode 码点", example = "123456")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String password) {

    @Override
    public String toString() {
        return "RegisterRequest[username=" + username + ", password=***]";
    }
}
