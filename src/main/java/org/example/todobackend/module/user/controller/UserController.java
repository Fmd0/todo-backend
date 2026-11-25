package org.example.todobackend.module.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.user.dto.UpdateProfileRequest;
import org.example.todobackend.module.user.dto.UserResponse;
import org.example.todobackend.module.user.service.UserService;
import org.example.todobackend.security.jwt.JwtPrincipal;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 当前用户信息与资料接口。
 */
@Validated
@RestController
@RequestMapping(path = "/api/users", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "用户", description = "当前用户信息与资料")
@SecurityRequirement(name = "bearerAuth")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * 获取令牌对应的当前用户。
     */
    @Operation(summary = "获取当前用户信息")
    @GetMapping("/me")
    public UserResponse getCurrentUser(@AuthenticationPrincipal JwtPrincipal principal) {
        return userService.getCurrentUser(userIdOf(principal));
    }

    /**
     * 更新当前用户的昵称或头像；只包含不可修改字段的请求返回 422。
     */
    @Operation(summary = "更新当前用户资料", description = "只允许修改 nickname 与 avatarId")
    @PatchMapping("/me")
    public UserResponse updateCurrentUser(@AuthenticationPrincipal JwtPrincipal principal,
                                          @RequestBody(required = false) UpdateProfileRequest request) {
        return userService.updateCurrentUser(userIdOf(principal), request);
    }

    private String userIdOf(JwtPrincipal principal) {
        if (principal == null || principal.userId() == null || principal.userId().isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.message());
        }
        return principal.userId();
    }
}
