package org.example.todobackend.module.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.todobackend.module.user.entity.Role;

/**
 * 角色数据访问。
 */
public interface RoleMapper extends BaseMapper<Role> {

    /**
     * 按角色编码查询角色。
     *
     * @param code 角色编码
     * @return 匹配的角色，不存在时返回 null
     */
    @Select("SELECT id, code, name, created_at, updated_at FROM roles WHERE code = #{code}")
    Role selectByCode(@Param("code") String code);
}
