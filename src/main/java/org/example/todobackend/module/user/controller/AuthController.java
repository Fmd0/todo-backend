package org.example.todobackend.module.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.todobackend.module.user.dto.AuthResponse;
import org.example.todobackend.module.user.dto.LoginRequest;
import org.example.todobackend.module.user.dto.RegisterRequest;
import org.example.todobackend.module.user.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 注册与登录接口。
 */
@Validated
@RestController
@RequestMapping(path = "/api/auth", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "认证", description = "注册与登录")
@SecurityRequirements
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    /**
     * 注册并立即登录，成功返回 201。
     */
    @Operation(summary = "注册并登录", description = "用户名全局唯一且区分大小写；注册成功即签发访问令牌")
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@RequestBody(required = false) RegisterRequest request) {
        return userService.register(request);
    }

    /**
     * 用户名密码登录，成功返回 200。
     */
    @Operation(summary = "登录", description = "用户名或密码错误统一返回 401 INVALID_CREDENTIALS")
    @PostMapping("/login")
    public AuthResponse login(@RequestBody(required = false) LoginRequest request) {
        return userService.login(request);
    }
}
