package org.example.todobackend.module.mall.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 积分流水实体。只追加，不更新、不删除。
 */
@Getter
@Setter
@TableName("point_transactions")
public class PointTransaction {

    @TableId(value = "id", type = IdType.INPUT)
    private String id;

    @TableField("user_id")
    private String userId;

    /**
     * 正数为获得，负数为扣减，不能为 0。
     */
    private long amount;

    /**
     * focus_reward / redeem / admin_adjustment。
     */
    private String reason;

    @TableField("reference_id")
    private String referenceId;

    /**
     * 专注奖励事件 ID；focus_reward 必填，其他原因为空。
     */
    @TableField("source_event_id")
    private String sourceEventId;

    private String note;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
