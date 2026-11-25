package org.example.todobackend.module.user.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class PasswordHasherTest {

    private final PasswordHasher passwordHasher = new PasswordHasher(new BCryptPasswordEncoder(4));

    @Test
    void hashIsNotPlaintextAndMatchesOriginalPassword() {
        String password = "123456";

        String hash = passwordHasher.hash(password);

        assertThat(hash).isNotEqualTo(password);
        assertThat(hash).startsWith("$2");
        assertThat(passwordHasher.matches(password, hash)).isTrue();
        assertThat(passwordHasher.matches("wrong-password", hash)).isFalse();
    }

    @Test
    void hashUsesRandomSalt() {
        String first = passwordHasher.hash("123456");
        String second = passwordHasher.hash("123456");

        assertThat(first).isNotEqualTo(second);
        assertThat(passwordHasher.matches("123456", first)).isTrue();
        assertThat(passwordHasher.matches("123456", second)).isTrue();
    }

    @Test
    void supportsPasswordsLongerThanBcryptByteLimit() {
        String password = "🐙".repeat(64);
        String other = "🐙".repeat(63) + "🦊";

        String hash = passwordHasher.hash(password);

        assertThat(passwordHasher.matches(password, hash)).isTrue();
        assertThat(passwordHasher.matches(other, hash)).isFalse();
    }

    @Test
    void nullInputsNeverMatch() {
        String hash = passwordHasher.hash("123456");

        assertThat(passwordHasher.matches(null, hash)).isFalse();
        assertThat(passwordHasher.matches("123456", null)).isFalse();
    }

    @Test
    void dummyMatchDoesNotThrow() {
        assertThatCode(() -> passwordHasher.matchesDummy("any-password")).doesNotThrowAnyException();
    }
}
