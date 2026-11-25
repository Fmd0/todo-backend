package org.example.todobackend.module.user.convert;

import org.example.todobackend.module.user.dto.UserResponse;
import org.example.todobackend.module.user.entity.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 用户实体与响应 DTO 的转换器。
 */
@Mapper(componentModel = "spring")
public interface UserConverter {

    /**
     * 实体转用户响应对象；时间按 UTC 解释，保证接口输出带 {@code Z}。
     */
    @Mapping(target = "createdAt", source = "createdAt", qualifiedByName = "localDateTimeToInstant")
    @Mapping(target = "updatedAt", source = "updatedAt", qualifiedByName = "localDateTimeToInstant")
    UserResponse toResponse(User user);

    @Named("localDateTimeToInstant")
    default Instant localDateTimeToInstant(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
