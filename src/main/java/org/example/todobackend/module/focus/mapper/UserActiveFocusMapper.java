package org.example.todobackend.module.focus.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.example.todobackend.module.focus.entity.UserActiveFocus;

/**
 * 活跃专注会话指针 Mapper。
 */
public interface UserActiveFocusMapper extends BaseMapper<UserActiveFocus> {

    /**
     * 删除指针必须同时匹配 user_id 与 session_id，避免旧会话误删新指针。
     */
    @Delete("DELETE FROM user_active_focus WHERE user_id = #{userId} AND session_id = #{sessionId}")
    int deleteByUserAndSession(@Param("userId") String userId,
                               @Param("sessionId") String sessionId);
}
