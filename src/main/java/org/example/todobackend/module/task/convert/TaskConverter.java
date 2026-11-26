package org.example.todobackend.module.task.convert;

import org.example.todobackend.module.task.dto.TaskResponse;
import org.example.todobackend.module.task.entity.Task;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 任务实体与响应 DTO 的转换器。
 */
@Mapper(componentModel = "spring")
public interface TaskConverter {

    /**
     * 实体转任务响应；日期保持字面值，时间按 UTC 解释。
     */
    @Mapping(target = "date", source = "taskDate", qualifiedByName = "localDateToString")
    @Mapping(target = "createdAt", source = "createdAt", qualifiedByName = "localDateTimeToInstant")
    @Mapping(target = "updatedAt", source = "updatedAt", qualifiedByName = "localDateTimeToInstant")
    TaskResponse toResponse(Task task);

    @Named("localDateToString")
    default String localDateToString(LocalDate value) {
        return value == null ? null : value.toString();
    }

    @Named("localDateTimeToInstant")
    default Instant localDateTimeToInstant(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
