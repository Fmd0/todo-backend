package org.example.todobackend.module.user.security;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * 密码哈希与比对。
 *
 * <p>BCrypt 只处理前 72 字节，而接口允许 64 个 Unicode 码点（可能远超 72 字节）。
 * 因此先对 UTF-8 密码做 SHA-256，把固定长度的十六进制摘要交给 BCrypt(12)，
 * 避免长密码被静默截断。数据库里保存的仍然是不可逆的 BCrypt 哈希。</p>
 *
 * <p>本类不记录任何密码或哈希日志。</p>
 */
@Component
public class PasswordHasher {

    private static final String DIGEST_ALGORITHM = "SHA-256";

    private final PasswordEncoder passwordEncoder;

    private final String dummyHash;

    public PasswordHasher(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
        // 用户不存在时也执行一次等价的 BCrypt 比对，降低通过响应时间枚举账号的风险。
        this.dummyHash = passwordEncoder.encode(preHash(UUID.randomUUID().toString()));
    }

    /**
     * 生成不可逆密码哈希。
     */
    public String hash(String rawPassword) {
        return passwordEncoder.encode(preHash(rawPassword));
    }

    /**
     * 比对原始密码与数据库哈希。
     */
    public boolean matches(String rawPassword, String passwordHash) {
        if (rawPassword == null || passwordHash == null) {
            return false;
        }
        return passwordEncoder.matches(preHash(rawPassword), passwordHash);
    }

    /**
     * 用户不存在时执行的占位比对，目标是不改变失败响应与大致耗时。
     */
    public void matchesDummy(String rawPassword) {
        if (rawPassword != null) {
            passwordEncoder.matches(preHash(rawPassword), dummyHash);
        }
    }

    private String preHash(String rawPassword) {
        try {
            MessageDigest digest = MessageDigest.getInstance(DIGEST_ALGORITHM);
            byte[] hash = digest.digest(rawPassword.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            // SHA-256 是 JDK 必须提供的算法，正常情况下不可达。
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
