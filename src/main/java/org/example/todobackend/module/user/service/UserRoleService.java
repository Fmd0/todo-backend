package org.example.todobackend.module.user.service;

import java.util.Set;

/**
 * 用户角色关系服务。
 */
public interface UserRoleService {

    /**
     * 将指定用户关联到默认角色（普通用户）。
     *
     * @param userId 用户 ID
     */
    void assignDefaultRole(String userId);

    /**
     * 查询指定用户的角色编码。
     *
     * @param userId 用户 ID
     * @return 角色编码集合
     */
    Set<String> findRoleCodes(String userId);
}
