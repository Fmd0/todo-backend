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
@TableName("mall_items")
public class MallItem {

    @TableId(value = "id", type = IdType.INPUT)
    private String id;

    private String name;

    private String description;

    private String emoji;

    private String tone;

    private int points;

    private String tag;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
