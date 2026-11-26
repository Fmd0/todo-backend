package org.example.todobackend.module.mall.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.todobackend.module.mall.entity.MallItem;

/**
 * 礼品目录 Mapper。
 */
public interface MallItemMapper extends BaseMapper<MallItem> {

    /**
     * 兑换时锁定礼品行，避免管理员的并发修改/删除造成价格与存在性不一致。
     */
    @Select("""
            SELECT id, name, description, emoji, tone, points, tag, created_at, updated_at
            FROM mall_items
            WHERE id = #{id}
            FOR UPDATE
            """)
    MallItem selectByIdForUpdate(@Param("id") String id);
}
