package org.example.todobackend.security.role;

/**
 * 系统内置角色编码，同时用于访问令牌中的角色声明与 {@code @RequireRole} 校验。
 */
public enum RoleCode {

    USER;

    private static final String AUTHORITY_PREFIX = "ROLE_";

    /**
     * 返回写入数据库与访问令牌的角色编码。
     *
     * @return 角色编码
     */
    public String code() {
        return name();
    }

    /**
     * 返回 Spring Security 使用的权限标识。
     *
     * @return 带 ROLE_ 前缀的权限标识
     */
    public String authority() {
        return authorityOf(name());
    }

    /**
     * 将角色编码转换为 Spring Security 权限标识。
     *
     * @param code 角色编码
     * @return 带 ROLE_ 前缀的权限标识
     */
    public static String authorityOf(String code) {
        return AUTHORITY_PREFIX + code;
    }
}
