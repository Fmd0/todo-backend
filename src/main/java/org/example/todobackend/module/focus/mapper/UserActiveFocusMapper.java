package org.example.todobackend.module.focus.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.example.todobackend.module.focus.entity.UserActiveFocus;

public interface UserActiveFocusMapper extends BaseMapper<UserActiveFocus> {

    @Delete("DELETE FROM user_active_focus WHERE user_id = #{userId} AND session_id = #{sessionId}")
    int deleteByUserAndSession(@Param("userId") String userId, @Param("sessionId") String sessionId);
}
