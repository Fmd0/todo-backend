package org.example.todobackend.module.mall.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 兑换记录实体，保存兑换时的礼品快照。
 */
@Getter
@Setter
@TableName("redeemed_gifts")
public class RedeemedGift {

    @TableId(value = "id", type = IdType.INPUT)
    private String id;

    @TableField("user_id")
    private String userId;

    @TableField("item_id")
    private String itemId;

    @TableField("item_name")
    private String itemName;

    @TableField("item_emoji")
    private String itemEmoji;

    @TableField("item_tone")
    private String itemTone;

    @TableField("points_spent")
    private int pointsSpent;

    @TableField("redeemed_at")
    private LocalDateTime redeemedAt;
}
