package org.example.todobackend.module.user.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import org.example.todobackend.common.jackson.StrictStringDeserializer;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 登录请求。
 *
 * <p>{@code toString()} 不输出密码。</p>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(name = "LoginRequest", description = "登录请求")
public record LoginRequest(

        @Schema(description = "登录用户名，去除首尾空白后精确匹配，区分大小写", example = "demo")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String username,

        @Schema(description = "密码，按原样精确比对", example = "123456")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String password) {

    @Override
    public String toString() {
        return "LoginRequest[username=" + username + ", password=***]";
    }
}
