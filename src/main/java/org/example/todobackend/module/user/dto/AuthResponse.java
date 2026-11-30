package org.example.todobackend.module.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.ToString;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "AuthResponse", description = "认证对象")
public class AuthResponse {

    @Schema(description = "访问令牌，客户端只保存并回传，不解析内容", example = "opaque-access-token")
    @ToString.Exclude
    private String accessToken;

    @Schema(description = "当前用户对象")
    private UserResponse user;
}
