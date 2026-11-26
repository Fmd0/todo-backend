package org.example.todobackend.module.task.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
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

/**
 * 当前用户的任务接口。
 *
 * <p>当前用户只由访问令牌确定；不接受任何客户端传入的 userId、owner 参数。</p>
 */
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

    /**
     * 查询当前用户某一天的全部任务。
     */
    @Operation(summary = "查询某日任务", description = "只返回当前用户该日期的任务，按 createdAt、id 升序")
    @GetMapping
    public List<TaskResponse> list(@AuthenticationPrincipal JwtPrincipal principal,
                                   @RequestParam(value = "date", required = false) String date) {
        return taskService.listByDate(userIdOf(principal), date);
    }

    /**
     * 新增任务。
     */
    @Operation(summary = "新增任务")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TaskResponse create(@AuthenticationPrincipal JwtPrincipal principal,
                               @RequestBody(required = false) TaskSaveRequest request) {
        return taskService.create(userIdOf(principal), request);
    }

    /**
     * 全量更新任务可编辑字段。
     */
    @Operation(summary = "全量更新任务")
    @PutMapping("/{id}")
    public TaskResponse update(@AuthenticationPrincipal JwtPrincipal principal,
                               @PathVariable("id") String id,
                               @RequestBody(required = false) TaskSaveRequest request) {
        return taskService.update(userIdOf(principal), id, request);
    }

    /**
     * 物理删除任务，成功返回 204。
     */
    @Operation(summary = "删除任务")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal JwtPrincipal principal,
                       @PathVariable("id") String id) {
        taskService.delete(userIdOf(principal), id);
    }

    private String userIdOf(JwtPrincipal principal) {
        if (principal == null || principal.userId() == null || principal.userId().isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.message());
        }
        return principal.userId();
    }
}
