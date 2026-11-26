package org.example.todobackend.module.mall.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.todobackend.module.mall.entity.PointTransaction;

import java.time.LocalDateTime;

/**
 * 积分流水 Mapper。只提供追加写入与汇总读取。
 */
public interface PointTransactionMapper extends BaseMapper<PointTransaction> {

    /**
     * 当前用户全部流水汇总，即积分余额。
     */
    @Select("""
            SELECT CAST(COALESCE(SUM(amount), 0) AS SIGNED)
            FROM point_transactions
            WHERE user_id = #{userId}
            """)
    Long sumPoints(@Param("userId") String userId);

    /**
     * 指定 UTC 时间区间内正向 focus_reward 流水之和。
     */
    @Select("""
            SELECT CAST(COALESCE(SUM(amount), 0) AS SIGNED)
            FROM point_transactions
            WHERE user_id = #{userId}
              AND reason = 'focus_reward'
              AND amount > 0
              AND created_at >= #{start}
              AND created_at < #{end}
            """)
    Long sumFocusReward(@Param("userId") String userId,
                        @Param("start") LocalDateTime start,
                        @Param("end") LocalDateTime end);
}
