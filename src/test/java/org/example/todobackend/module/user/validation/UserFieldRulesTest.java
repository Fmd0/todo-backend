package org.example.todobackend.module.user.validation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class UserFieldRulesTest {

    private Map<String, String> errors;

    @BeforeEach
    void setUp() {
        errors = new LinkedHashMap<>();
    }

    @Test
    void registrationUsernameTrimsAndAcceptsTwoCodePoints() {
        assertThat(UserFieldRules.registrationUsername(" demo ", errors)).isEqualTo("demo");
        assertThat(errors).isEmpty();

        assertThat(UserFieldRules.registrationUsername("🐙🐙", errors)).isEqualTo("🐙🐙");
        assertThat(errors).isEmpty();
    }

    @Test
    void registrationUsernameAcceptsExactly32CodePoints() {
        String username = "a".repeat(32);

        assertThat(UserFieldRules.registrationUsername(username, errors)).isEqualTo(username);
        assertThat(errors).isEmpty();
    }

    @Test
    void registrationUsernameRejectsMoreThan32CodePoints() {
        assertThat(UserFieldRules.registrationUsername("a".repeat(33), errors)).isNull();
        assertThat(errors).containsEntry("username", UserFieldRules.USERNAME_TOO_LONG);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    void registrationUsernameRejectsEmpty(String raw) {
        assertThat(UserFieldRules.registrationUsername(raw, errors)).isNull();
        assertThat(errors).containsEntry("username", UserFieldRules.USERNAME_REQUIRED);
    }

    @Test
    void registrationUsernameRejectsOneCodePoint() {
        assertThat(UserFieldRules.registrationUsername("a", errors)).isNull();
        assertThat(errors).containsEntry("username", UserFieldRules.USERNAME_TOO_SHORT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"a b", "a\tb", "a\nb", "a\u0000b", "a\u00A0b"})
    void registrationUsernameRejectsWhitespaceAndControlCharacters(String raw) {
        assertThat(UserFieldRules.registrationUsername(raw, errors)).isNull();
        assertThat(errors).containsEntry("username", UserFieldRules.USERNAME_INVALID_CHARS);
    }

    @Test
    void registrationPasswordKeepsRawValueAndAllowsInnerSpace() {
        assertThat(UserFieldRules.registrationPassword(" 123456 ", errors)).isEqualTo(" 123456 ");
        assertThat(errors).isEmpty();

        assertThat(UserFieldRules.registrationPassword("123 456", errors)).isEqualTo("123 456");
        assertThat(errors).isEmpty();
    }

    @Test
    void registrationPasswordCountsCodePoints() {
        String emojiPassword = "🐙".repeat(64);

        assertThat(UserFieldRules.registrationPassword(emojiPassword, errors)).isEqualTo(emojiPassword);
        assertThat(errors).isEmpty();
    }

    @Test
    void registrationPasswordRejectsTooLong() {
        assertThat(UserFieldRules.registrationPassword("a".repeat(65), errors)).isNull();
        assertThat(errors).containsEntry("password", UserFieldRules.PASSWORD_TOO_LONG);
    }

    @Test
    void registrationPasswordRejectsTooShort() {
        assertThat(UserFieldRules.registrationPassword("12345", errors)).isNull();
        assertThat(errors).containsEntry("password", UserFieldRules.PASSWORD_TOO_SHORT);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void registrationPasswordRejectsMissing(String raw) {
        assertThat(UserFieldRules.registrationPassword(raw, errors)).isNull();
        assertThat(errors).containsEntry("password", UserFieldRules.PASSWORD_REQUIRED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"      ", "12345\n", "123456\t", "12345\u0000"})
    void registrationPasswordRejectsAllWhitespaceOrControl(String raw) {
        assertThat(UserFieldRules.registrationPassword(raw, errors)).isNull();
        assertThat(errors).containsEntry("password", UserFieldRules.PASSWORD_INVALID_CHARS);
    }

    @Test
    void loginUsernameOnlyChecksNonEmptyAndTrims() {
        assertThat(UserFieldRules.loginUsername(" demo ", errors)).isEqualTo("demo");
        assertThat(errors).isEmpty();

        assertThat(UserFieldRules.loginUsername("a", errors)).isEqualTo("a");
        assertThat(errors).isEmpty();

        assertThat(UserFieldRules.loginUsername("a b", errors)).isEqualTo("a b");
        assertThat(errors).isEmpty();
    }

    @Test
    void loginUsernameRejectsBlank() {
        assertThat(UserFieldRules.loginUsername("   ", errors)).isNull();
        assertThat(errors).containsEntry("username", UserFieldRules.USERNAME_REQUIRED);
    }

    @Test
    void loginPasswordOnlyChecksEmpty() {
        assertThat(UserFieldRules.loginPassword("   ", errors)).isEqualTo("   ");
        assertThat(errors).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    void loginPasswordRejectsMissing(String raw) {
        assertThat(UserFieldRules.loginPassword(raw, errors)).isNull();
        assertThat(errors).containsEntry("password", UserFieldRules.PASSWORD_REQUIRED);
    }

    @Test
    void nicknameTrimsAndCountsCodePoints() {
        assertThat(UserFieldRules.nickname(" 小章鱼 ", errors)).isEqualTo("小章鱼");
        assertThat(errors).isEmpty();

        String emojiNickname = "🐙".repeat(16);
        assertThat(UserFieldRules.nickname(emojiNickname, errors)).isEqualTo(emojiNickname);
        assertThat(errors).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void nicknameRejectsBlank(String raw) {
        assertThat(UserFieldRules.nickname(raw, errors)).isNull();
        assertThat(errors).containsEntry("nickname", UserFieldRules.NICKNAME_REQUIRED);
    }

    @Test
    void nicknameRejectsTooLong() {
        assertThat(UserFieldRules.nickname("a".repeat(17), errors)).isNull();
        assertThat(errors).containsEntry("nickname", UserFieldRules.NICKNAME_TOO_LONG);
    }

    @Test
    void nicknameRejectsControlCharacters() {
        assertThat(UserFieldRules.nickname("小\u0000章鱼", errors)).isNull();
        assertThat(errors).containsEntry("nickname", UserFieldRules.NICKNAME_INVALID_CHARS);
    }

    @Test
    void nicknameAllowsInnerWhitespace() {
        assertThat(UserFieldRules.nickname("小 章鱼", errors)).isEqualTo("小 章鱼");
        assertThat(errors).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"octopus", "fox", "whale", "cat", "rabbit", "sunflower", "penguin", "moon"})
    void avatarIdAcceptsPresetValues(String avatarId) {
        assertThat(UserFieldRules.avatarId(avatarId, errors)).isEqualTo(avatarId);
        assertThat(errors).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"unknown", " octopus ", "OCTOPUS"})
    void avatarIdRejectsUnknownValues(String avatarId) {
        assertThat(UserFieldRules.avatarId(avatarId, errors)).isNull();
        assertThat(errors).containsEntry("avatarId", UserFieldRules.AVATAR_NOT_FOUND);
    }
}
