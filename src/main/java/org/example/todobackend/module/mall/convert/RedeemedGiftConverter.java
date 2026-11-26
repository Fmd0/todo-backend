package org.example.todobackend.module.mall.convert;

import org.example.todobackend.module.mall.dto.RedeemedGiftResponse;
import org.example.todobackend.module.mall.entity.RedeemedGift;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 兑换记录实体与响应 DTO 的转换器。
 */
@Mapper(componentModel = "spring")
public interface RedeemedGiftConverter {

    @Mapping(target = "name", source = "itemName")
    @Mapping(target = "emoji", source = "itemEmoji")
    @Mapping(target = "tone", source = "itemTone")
    @Mapping(target = "points", source = "pointsSpent")
    @Mapping(target = "redeemedAt", source = "redeemedAt", qualifiedByName = "localDateTimeToInstant")
    RedeemedGiftResponse toResponse(RedeemedGift redeemedGift);

    @Named("localDateTimeToInstant")
    default Instant localDateTimeToInstant(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
