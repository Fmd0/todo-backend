package org.example.todobackend.module.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.todobackend.module.user.entity.UserRole;

import java.util.List;

/**
 * 用户角色关系数据访问。
 */
public interface UserRoleMapper extends BaseMapper<UserRole> {

    /**
     * 查询用户拥有的角色编码。
     *
     * @param userId 用户 ID
     * @return 角色编码列表
     */
    @Select("SELECT r.code FROM user_roles ur JOIN roles r ON r.id = ur.role_id "
        + "WHERE ur.user_id = #{userId} ORDER BY r.code")
    List<String> selectRoleCodesByUserId(@Param("userId") String userId);
}
