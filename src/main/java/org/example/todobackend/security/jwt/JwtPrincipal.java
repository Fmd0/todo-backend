package org.example.todobackend.security.jwt;

/**
 * 从访问令牌解析出的当前用户标识。
 *
 * <p>只保存用户 ID，不保存用户名、密码或令牌本身。</p>
 */
public record JwtPrincipal(String userId) {
}
