package org.example.todobackend.module.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

    @Operation(summary = "获取当前用户信息")
    @GetMapping("/me")
    public UserResponse getCurrentUser(@AuthenticationPrincipal JwtPrincipal principal) {
        return userService.getCurrentUser(userIdOf(principal));
    }

    @Operation(summary = "更新当前用户资料", description = "只允许修改 nickname 与 avatarId")
    @PatchMapping("/me")
    public UserResponse updateCurrentUser(@AuthenticationPrincipal JwtPrincipal principal,
                                          @Valid @RequestBody(required = false) UpdateProfileRequest request) {
        return userService.updateCurrentUser(userIdOf(principal), request);
    }

    private String userIdOf(JwtPrincipal principal) {
        if (principal == null || principal.getUserId() == null || principal.getUserId().isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.message());
        }
        return principal.getUserId();
    }
}
