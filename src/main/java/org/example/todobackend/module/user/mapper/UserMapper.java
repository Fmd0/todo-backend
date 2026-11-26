package org.example.todobackend.module.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.todobackend.module.user.entity.User;

/**
 * 用户表 Mapper。
 */
public interface UserMapper extends BaseMapper<User> {

    /**
     * 在当前事务内锁定用户行，用于积分等需要按用户串行化的场景。
     */
    @Select("SELECT id FROM users WHERE id = #{id} FOR UPDATE")
    String lockById(@Param("id") String id);
}
