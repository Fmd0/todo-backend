package org.example.todobackend.module.user.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * 用户对象，注册、登录、获取当前用户、更新资料四个接口共用。
 */
@Schema(name = "UserResponse", description = "用户对象")
public record UserResponse(

        @Schema(description = "用户唯一标识（UUID v4）", example = "7c9e6679-7425-40de-944b-e07fc1f90ae7")
        String id,

        @Schema(description = "登录用户名", example = "demo")
        String username,

        @Schema(description = "展示昵称", example = "小章鱼")
        String nickname,

        @Schema(description = "预置头像 ID", example = "octopus")
        String avatarId,

        @Schema(description = "创建时间（UTC）", example = "2026-11-25T01:00:00.000Z")
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
        Instant createdAt,

        @Schema(description = "更新时间（UTC）", example = "2026-11-25T01:10:00.000Z")
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
        Instant updatedAt) {
}
