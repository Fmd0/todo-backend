package org.example.todobackend.module.mall.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.todobackend.module.mall.entity.MallItem;

public interface MallItemMapper extends BaseMapper<MallItem> {

    @Select("""
        SELECT id, name, description, emoji, tone, points, tag, created_at, updated_at
        FROM mall_items
        WHERE id = #{id}
        FOR UPDATE
        """)
    MallItem selectByIdForUpdate(@Param("id") String id);
}
