package org.example.todobackend.module.focus.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 用户当前活跃专注会话指针；一个用户最多一行。
 */
@Getter
@Setter
@TableName("user_active_focus")
public class UserActiveFocus {

    @TableId(value = "user_id", type = IdType.INPUT)
    private String userId;

    @TableField("session_id")
    private String sessionId;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
