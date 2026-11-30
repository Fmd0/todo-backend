package org.example.todobackend.module.user.validation;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.example.todobackend.module.user.dto.LoginRequest;
import org.example.todobackend.module.user.dto.RegisterRequest;
import org.example.todobackend.module.user.dto.UpdateProfileRequest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserValidationTest {

    private static Validator validator;

    private static ObjectMapper objectMapper;

    @BeforeAll
    static void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
        objectMapper = new ObjectMapper();
    }

    @Test
    void trimsUsernameDuringDeserialization() throws Exception {
        RegisterRequest request = objectMapper.readValue(
            "{\"username\":\" demo \",\"password\":\"123456\"}", RegisterRequest.class);

        assertThat(request.getUsername()).isEqualTo("demo");
        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void rejectsNonStringUsernameDuringDeserialization() {
        assertThatThrownBy(() -> objectMapper.readValue(
            "{\"username\":123,\"password\":\"123456\"}", RegisterRequest.class))
            .hasMessageContaining("expected a string value");
    }

    @Test
    void acceptsValidRegistration() {
        assertThat(validator.validate(new RegisterRequest("demo", "123456"))).isEmpty();
        assertThat(validator.validate(new RegisterRequest("🐙🐙", "a".repeat(64)))).isEmpty();
    }

    @Test
    void validatesRegistrationUsername() {
        assertThat(message(new RegisterRequest(null, "123456"), "username")).isEqualTo("请输入用户名");
        assertThat(message(new RegisterRequest("a", "123456"), "username")).isEqualTo("用户名至少需要 2 个字符");
        assertThat(message(new RegisterRequest("a".repeat(33), "123456"), "username")).isEqualTo("用户名最多 32 个字符");
        assertThat(message(new RegisterRequest("a b", "123456"), "username")).isEqualTo("用户名不能包含空白或控制字符");
        assertThat(message(new RegisterRequest("a\tb", "123456"), "username")).isEqualTo("用户名不能包含空白或控制字符");
    }

    @Test
    void validatesRegistrationPassword() {
        assertThat(message(new RegisterRequest("demo", null), "password")).isEqualTo("请输入密码");
        assertThat(hasViolation(new RegisterRequest("demo", ""), "password")).isTrue();
        assertThat(message(new RegisterRequest("demo", "12345"), "password")).isEqualTo("密码至少需要 6 位");
        assertThat(message(new RegisterRequest("demo", "a".repeat(65)), "password")).isEqualTo("密码最多 64 位");
        assertThat(message(new RegisterRequest("demo", "      "), "password")).isEqualTo(
            "密码不能为空白字符或包含控制字符");
        assertThat(message(new RegisterRequest("demo", "12345\n"), "password")).isEqualTo(
            "密码不能为空白字符或包含控制字符");
    }

    @Test
    void validatesLoginFields() {
        assertThat(validator.validate(new LoginRequest("demo", "123456"))).isEmpty();
        assertThat(validator.validate(new LoginRequest(" demo ", "   "))).isEmpty();
        assertThat(message(new LoginRequest("   ", "123456"), "username")).isEqualTo("请输入用户名");
        assertThat(message(new LoginRequest("demo", ""), "password")).isEqualTo("请输入密码");
    }

    @Test
    void validatesProfileUpdateFieldsOnlyWhenPresent() {
        assertThat(validator.validate(new UpdateProfileRequest())).isEmpty();

        UpdateProfileRequest nullNickname = new UpdateProfileRequest();
        nullNickname.setNickname(null);
        assertThat(validator.validate(nullNickname)).isEmpty();

        UpdateProfileRequest blankNickname = new UpdateProfileRequest();
        blankNickname.setNickname("   ");
        assertThat(message(blankNickname, "nickname")).isEqualTo("昵称不能为空");

        UpdateProfileRequest longNickname = new UpdateProfileRequest();
        longNickname.setNickname("a".repeat(17));
        assertThat(message(longNickname, "nickname")).isEqualTo("昵称最多 16 个字符");

        UpdateProfileRequest controlNickname = new UpdateProfileRequest();
        controlNickname.setNickname("小\u0000章鱼");
        assertThat(message(controlNickname, "nickname")).isEqualTo("昵称不能包含控制字符");

        UpdateProfileRequest innerSpace = new UpdateProfileRequest();
        innerSpace.setNickname("小 章鱼");
        assertThat(validator.validate(innerSpace)).isEmpty();

        UpdateProfileRequest unknownAvatar = new UpdateProfileRequest();
        unknownAvatar.setAvatarId("dragon");
        assertThat(message(unknownAvatar, "avatarId")).isEqualTo("头像不存在");
    }

    @Test
    void reportsBothInvalidProfileFields() {
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setNickname("a".repeat(17));
        request.setAvatarId("dragon");

        Set<ConstraintViolation<UpdateProfileRequest>> violations = validator.validate(request);

        assertThat(violations).hasSize(2);
        assertThat(message(request, "nickname")).isEqualTo("昵称最多 16 个字符");
        assertThat(message(request, "avatarId")).isEqualTo("头像不存在");
    }

    private boolean hasViolation(Object bean, String field) {
        return validator.validate(bean)
            .stream()
            .anyMatch(violation -> violation.getPropertyPath().toString().equals(field));
    }

    private String message(Object bean, String field) {
        return validator.validate(bean)
            .stream()
            .filter(violation -> violation.getPropertyPath().toString().equals(field))
            .map(ConstraintViolation::getMessage)
            .findFirst()
            .orElse(null);
    }
}
