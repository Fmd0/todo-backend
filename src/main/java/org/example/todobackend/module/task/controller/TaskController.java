package org.example.todobackend.module.task.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.task.dto.TaskResponse;
import org.example.todobackend.module.task.dto.TaskSaveRequest;
import org.example.todobackend.module.task.service.TaskService;
import org.example.todobackend.security.jwt.JwtPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping(path = "/api/tasks", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "任务", description = "当前用户的任务创建、按日期查询、更新与删除")
@SecurityRequirement(name = "bearerAuth")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @Operation(summary = "查询某日任务", description = "只返回当前用户该日期的任务，按 createdAt、id 升序")
    @GetMapping
    public List<TaskResponse> list(@AuthenticationPrincipal JwtPrincipal principal,
                                   @NotBlank(message = "请选择任务日期") @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$", message = "任务日期格式不正确") @RequestParam(value = "date", required = false) String date) {
        return taskService.listByDate(userIdOf(principal), date);
    }

    @Operation(summary = "新增任务")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TaskResponse create(@AuthenticationPrincipal JwtPrincipal principal,
                               @Valid @RequestBody(required = false) TaskSaveRequest request) {
        return taskService.create(userIdOf(principal), request);
    }

    @Operation(summary = "全量更新任务")
    @PutMapping("/{id}")
    public TaskResponse update(@AuthenticationPrincipal JwtPrincipal principal, @PathVariable("id") String id,
                               @Valid @RequestBody(required = false) TaskSaveRequest request) {
        return taskService.update(userIdOf(principal), id, request);
    }

    @Operation(summary = "删除任务")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal JwtPrincipal principal, @PathVariable("id") String id) {
        taskService.delete(userIdOf(principal), id);
    }

    private String userIdOf(JwtPrincipal principal) {
        if (principal == null || principal.getUserId() == null || principal.getUserId().isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.message());
        }
        return principal.getUserId();
    }
}
