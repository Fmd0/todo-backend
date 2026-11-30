package org.example.todobackend.module.mall.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("point_transactions")
public class PointTransaction {

    @TableId(value = "id", type = IdType.INPUT)
    private String id;

    @TableField("user_id")
    private String userId;

    private long amount;

    private String reason;

    @TableField("reference_id")
    private String referenceId;

    @TableField("source_event_id")
    private String sourceEventId;

    private String note;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
