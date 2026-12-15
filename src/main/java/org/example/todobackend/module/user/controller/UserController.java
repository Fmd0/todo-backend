package org.example.todobackend.module.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.example.todobackend.module.user.dto.UpdateProfileRequest;
import org.example.todobackend.module.user.dto.UserResponse;
import org.example.todobackend.module.user.service.UserService;
import org.example.todobackend.security.annotation.RequireRole;
import org.example.todobackend.security.role.RoleCode;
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
    @RequireRole(RoleCode.USER)
    @GetMapping("/me")
    public UserResponse getCurrentUser(@AuthenticationPrincipal(expression = "userId") String userId) {
        return userService.getCurrentUser(userId);
    }

    @Operation(summary = "更新当前用户资料", description = "只允许修改 nickname 与 avatarId")
    @RequireRole(RoleCode.USER)
    @PatchMapping("/me")
    public UserResponse updateCurrentUser(@AuthenticationPrincipal(expression = "userId") String userId,
                                          @Valid @RequestBody(required = false) UpdateProfileRequest request) {
        return userService.updateCurrentUser(userId, request);
    }
}
