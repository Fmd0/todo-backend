package org.example.todobackend.module.mall.convert;

import org.example.todobackend.module.mall.dto.MallItemResponse;
import org.example.todobackend.module.mall.entity.MallItem;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface MallItemConverter {

    MallItemResponse toResponse(MallItem item);
}
