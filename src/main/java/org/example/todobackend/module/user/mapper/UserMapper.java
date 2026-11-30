package org.example.todobackend.module.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.todobackend.module.user.entity.User;

public interface UserMapper extends BaseMapper<User> {

    @Select("SELECT id FROM users WHERE id = #{id} FOR UPDATE")
    String lockById(@Param("id") String id);
}
