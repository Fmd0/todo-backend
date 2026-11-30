package org.example.todobackend.module.mall.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.todobackend.module.mall.entity.PointTransaction;

import java.time.LocalDateTime;

public interface PointTransactionMapper extends BaseMapper<PointTransaction> {

    @Select("""
        SELECT CAST(COALESCE(SUM(amount), 0) AS SIGNED)
        FROM point_transactions
        WHERE user_id = #{userId}
        """)
    Long sumPoints(@Param("userId") String userId);

    @Select("""
        SELECT CAST(COALESCE(SUM(amount), 0) AS SIGNED)
        FROM point_transactions
        WHERE user_id = #{userId}
          AND reason = 'focus_reward'
          AND amount > 0
          AND created_at >= #{start}
          AND created_at < #{end}
        """)
    Long sumFocusReward(@Param("userId") String userId, @Param("start") LocalDateTime start,
                        @Param("end") LocalDateTime end);
}
