package org.example.todobackend.module.mall.convert;

import org.example.todobackend.module.mall.dto.MallItemResponse;
import org.example.todobackend.module.mall.entity.MallItem;
import org.mapstruct.Mapper;

/**
 * 礼品实体与响应 DTO 的转换器。
 */
@Mapper(componentModel = "spring")
public interface MallItemConverter {

    MallItemResponse toResponse(MallItem item);
}
