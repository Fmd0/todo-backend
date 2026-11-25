package org.example.todobackend.module.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 注册与登录成功后的认证对象。
 */
@Schema(name = "AuthResponse", description = "认证对象")
public record AuthResponse(

        @Schema(description = "访问令牌，客户端只保存并回传，不解析内容", example = "opaque-access-token")
        String accessToken,

        @Schema(description = "当前用户对象")
        UserResponse user) {
}
