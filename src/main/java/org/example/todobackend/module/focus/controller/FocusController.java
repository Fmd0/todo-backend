package org.example.todobackend.module.focus.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.focus.dto.ActiveFocusResponse;
import org.example.todobackend.module.focus.dto.FocusSessionResponse;
import org.example.todobackend.module.focus.dto.FocusStartRequest;
import org.example.todobackend.module.focus.service.FocusService;
import org.example.todobackend.security.jwt.JwtPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 专注模式接口。当前用户只由访问令牌确定。
 */
@Validated
@RestController
@RequestMapping(path = "/api/focus-sessions", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "专注", description = "专注会话开始、活跃查询、心跳、暂停、继续、终止与完成")
@SecurityRequirement(name = "bearerAuth")
public class FocusController {

    private final FocusService focusService;

    public FocusController(FocusService focusService) {
        this.focusService = focusService;
    }

    @Operation(summary = "开始专注", description = "taskId 省略表示自由专注；已登录用户最多一个活跃会话")
    @PostMapping("/start")
    @ResponseStatus(HttpStatus.CREATED)
    public FocusSessionResponse start(@AuthenticationPrincipal JwtPrincipal principal,
                                      @RequestBody(required = false) FocusStartRequest request) {
        return focusService.start(userIdOf(principal), request);
    }

    @Operation(summary = "获取当前活跃专注会话", description = "没有活跃会话时返回 session/task 均为 null")
    @GetMapping("/active")
    public ActiveFocusResponse active(@AuthenticationPrincipal JwtPrincipal principal) {
        return focusService.getActive(userIdOf(principal));
    }

    @Operation(summary = "心跳同步并结算")
    @PostMapping("/{id}/heartbeat")
    public FocusSessionResponse heartbeat(@AuthenticationPrincipal JwtPrincipal principal,
                                          @PathVariable("id") String id) {
        return focusService.heartbeat(userIdOf(principal), id);
    }

    @Operation(summary = "暂停专注")
    @PostMapping("/{id}/pause")
    public FocusSessionResponse pause(@AuthenticationPrincipal JwtPrincipal principal,
                                      @PathVariable("id") String id) {
        return focusService.pause(userIdOf(principal), id);
    }

    @Operation(summary = "继续专注")
    @PostMapping("/{id}/resume")
    public FocusSessionResponse resume(@AuthenticationPrincipal JwtPrincipal principal,
                                       @PathVariable("id") String id) {
        return focusService.resume(userIdOf(principal), id);
    }

    @Operation(summary = "终止专注")
    @PostMapping("/{id}/terminate")
    public FocusSessionResponse terminate(@AuthenticationPrincipal JwtPrincipal principal,
                                          @PathVariable("id") String id) {
        return focusService.terminate(userIdOf(principal), id);
    }

    @Operation(summary = "完成专注")
    @PostMapping("/{id}/complete")
    public FocusSessionResponse complete(@AuthenticationPrincipal JwtPrincipal principal,
                                         @PathVariable("id") String id) {
        return focusService.complete(userIdOf(principal), id);
    }

    private String userIdOf(JwtPrincipal principal) {
        if (principal == null || principal.userId() == null || principal.userId().isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.message());
        }
        return principal.userId();
    }
}
