package org.example.todobackend.security.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * JWT 配置。
 */
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    /**
     * 签名密钥，必须通过环境变量注入，长度至少 32 字节。
     */
    private String secret;

    /**
     * 访问令牌有效期，默认 7 天。
     */
    private Duration ttl = Duration.ofDays(7);

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public Duration getTtl() {
        return ttl;
    }

    public void setTtl(Duration ttl) {
        this.ttl = ttl;
    }
}
