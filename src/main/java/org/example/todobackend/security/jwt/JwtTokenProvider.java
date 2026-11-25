package org.example.todobackend.security.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/**
 * 访问令牌签发与校验。
 *
 * <p>令牌使用 HS256 签名，{@code sub} 为用户 ID，有效期默认 7 天。服务端不保存会话，
 * 因此同一用户多次登录签发的历史令牌在过期前都有效，本期不做撤销。</p>
 *
 * <p>令牌内容不写入日志；解析失败、过期、签名不匹配统一返回 {@link Optional#empty()}。</p>
 */
@Component
public class JwtTokenProvider {

    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey signingKey;
    private final Duration ttl;
    private final Clock clock;

    public JwtTokenProvider(JwtProperties properties, Clock clock) {
        String secret = properties.getSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("app.jwt.secret is required; set the JWT_SECRET environment variable");
        }
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes");
        }
        Duration configuredTtl = properties.getTtl();
        if (configuredTtl == null || configuredTtl.isZero() || configuredTtl.isNegative()) {
            throw new IllegalStateException("app.jwt.ttl must be positive");
        }
        this.signingKey = Keys.hmacShaKeyFor(secretBytes);
        this.ttl = configuredTtl;
        this.clock = clock;
    }

    /**
     * 为用户签发新的访问令牌。
     *
     * @param userId 用户 ID，不能为空
     * @return 紧凑格式的签名令牌
     */
    public String issueToken(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("userId must not be blank");
        }
        Instant now = clock.instant();
        return Jwts.builder()
                .subject(userId)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 校验令牌并解析用户标识。
     *
     * @param token 客户端回传的访问令牌
     * @return 合法且未过期时返回 principal，否则返回空
     */
    public Optional<JwtPrincipal> parse(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String userId = claims.getSubject();
            if (userId == null || userId.isBlank()) {
                return Optional.empty();
            }
            Date expiration = claims.getExpiration();
            if (expiration == null || !expiration.toInstant().isAfter(clock.instant())) {
                return Optional.empty();
            }
            return Optional.of(new JwtPrincipal(userId));
        } catch (JwtException | IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    /**
     * 当前配置的令牌有效期，供文档与测试读取。
     */
    public Duration ttl() {
        return ttl;
    }
}
