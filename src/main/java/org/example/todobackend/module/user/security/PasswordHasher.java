package org.example.todobackend.module.user.security;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

@Component
public class PasswordHasher {

    private static final String DIGEST_ALGORITHM = "SHA-256";

    private final PasswordEncoder passwordEncoder;

    private final String dummyHash;

    public PasswordHasher(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;

        this.dummyHash = passwordEncoder.encode(preHash(UUID.randomUUID().toString()));
    }

    public String hash(String rawPassword) {
        return passwordEncoder.encode(preHash(rawPassword));
    }

    public boolean matches(String rawPassword, String passwordHash) {
        if (rawPassword == null || passwordHash == null) {
            return false;
        }
        return passwordEncoder.matches(preHash(rawPassword), passwordHash);
    }

    public void matchesDummy(String rawPassword) {
        // 用户不存在时也执行一次等价比对，降低按响应时间枚举账号的风险。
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
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
