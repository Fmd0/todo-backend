package org.example.todobackend.module.user.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 用户表实体，与 {@code users} 表一一对应。
 *
 * <p>不实现 {@code toString()}，避免密码哈希被意外写入日志。</p>
 */
@Getter
@Setter
@TableName("users")
public class User {

    /**
     * UUID v4 字符串，服务端生成，客户端只读。
     */
    @TableId(value = "id", type = IdType.INPUT)
    private String id;

    /**
     * 登录用户名，全局唯一且区分大小写。
     */
    private String username;

    /**
     * BCrypt 密码哈希，任何响应和日志都不得输出。
     */
    @TableField("password_hash")
    private String passwordHash;

    /**
     * 展示昵称，允许重复。
     */
    private String nickname;

    /**
     * 预置头像 ID。
     */
    @TableField("avatar_id")
    private String avatarId;

    /**
     * 创建时间，统一以 UTC 存储。
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 更新时间，仅在昵称或头像实际变化时由 Service 刷新。
     */
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
