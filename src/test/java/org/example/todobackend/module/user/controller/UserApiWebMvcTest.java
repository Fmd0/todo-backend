package org.example.todobackend.module.user.controller;

import org.example.todobackend.common.config.SecurityConfig;
import org.example.todobackend.common.config.TimeConfig;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.user.dto.AuthResponse;
import org.example.todobackend.module.user.dto.UpdateProfileRequest;
import org.example.todobackend.module.user.dto.UserResponse;
import org.example.todobackend.module.user.service.UserService;
import org.example.todobackend.security.handler.RestAccessDeniedHandler;
import org.example.todobackend.security.handler.RestAuthenticationEntryPoint;
import org.example.todobackend.security.jwt.JwtTokenProvider;
import org.example.todobackend.support.AopTestConfig;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuthController.class, UserController.class},
        excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@ActiveProfiles("test")
@Import({
        SecurityConfig.class,
        AopTestConfig.class,
        TimeConfig.class,
        JwtTokenProvider.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
class UserApiWebMvcTest {

    private static final String USER_ID = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
    private static final Instant CREATED_AT = Instant.parse("2026-11-25T01:00:00Z");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtTokenProvider tokenProvider;

    @MockBean
    private UserService userService;

    @Test
    void registerReturns201WithAccessTokenAndUser() throws Exception {
        when(userService.register(any())).thenReturn(new AuthResponse("access-token", userResponse()));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"demo","password":"123456"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.accessToken").value("access-token"))
                .andExpect(jsonPath("$.user.id").value(USER_ID))
                .andExpect(jsonPath("$.user.username").value("demo"))
                .andExpect(jsonPath("$.user.nickname").value("小章鱼"))
                .andExpect(jsonPath("$.user.avatarId").value("octopus"))
                .andExpect(jsonPath("$.user.createdAt").value("2026-11-25T01:00:00.000Z"))
                .andExpect(jsonPath("$.user.password").doesNotExist())
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void loginReturns200WithAccessTokenAndUser() throws Exception {
        when(userService.login(any())).thenReturn(new AuthResponse("new-token", userResponse()));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"demo","password":"123456"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("new-token"))
                .andExpect(jsonPath("$.user.username").value("demo"));
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.error.message").value("请求格式不正确"))
                .andExpect(jsonPath("$.error.fields").doesNotExist());
    }

    @Test
    void fieldTypeMismatchReturns422() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":123,"password":"123456"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.username").value("用户名格式不正确"));
    }

    @Test
    void businessValidationErrorReturns422WithFields() throws Exception {
        when(userService.register(any())).thenThrow(new BusinessException(
                ErrorCode.VALIDATION_ERROR, "用户名至少需要 2 个字符", Map.of("username", "用户名至少需要 2 个字符")));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"a","password":"123456"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.message").value("用户名至少需要 2 个字符"))
                .andExpect(jsonPath("$.error.fields.username").value("用户名至少需要 2 个字符"));
    }

    @Test
    void duplicateUsernameReturns409() throws Exception {
        when(userService.register(any())).thenThrow(new BusinessException(
                ErrorCode.USERNAME_TAKEN, "该用户名已被注册"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"demo","password":"123456"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("USERNAME_TAKEN"))
                .andExpect(jsonPath("$.error.message").value("该用户名已被注册"));
    }

    @Test
    void invalidCredentialsReturns401WithFixedMessage() throws Exception {
        when(userService.login(any())).thenThrow(new BusinessException(
                ErrorCode.INVALID_CREDENTIALS, "用户名或密码错误"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"demo","password":"wrong"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.error.message").value("用户名或密码错误"));
    }

    @Test
    void getCurrentUserWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.error.message").value("登录已失效，请重新登录"));

        verify(userService, never()).getCurrentUser(any());
    }

    @Test
    void getCurrentUserWithInvalidTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void getCurrentUserWithValidTokenReturnsUser() throws Exception {
        when(userService.getCurrentUser(USER_ID)).thenReturn(userResponse());

        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(USER_ID))
                .andExpect(jsonPath("$.username").value("demo"))
                .andExpect(jsonPath("$.nickname").value("小章鱼"))
                .andExpect(jsonPath("$.avatarId").value("octopus"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void getCurrentUserWithoutRequiredRoleReturns403() throws Exception {
        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenProvider.issueToken(USER_ID, Set.of())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.error.message").value("没有访问权限"));

        verify(userService, never()).getCurrentUser(any());
    }

    @Test
    void patchWithoutTokenReturns401() throws Exception {
        mockMvc.perform(patch("/api/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"新昵称"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void patchNicknameReturnsUpdatedUser() throws Exception {
        UserResponse updated = new UserResponse(
                USER_ID, "demo", "新昵称", "octopus", CREATED_AT, CREATED_AT.plusSeconds(60));
        when(userService.updateCurrentUser(eq(USER_ID), any())).thenReturn(updated);

        mockMvc.perform(patch("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"新昵称"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("新昵称"))
                .andExpect(jsonPath("$.updatedAt").value("2026-11-25T01:01:00.000Z"));

        ArgumentCaptor<UpdateProfileRequest> requestCaptor = ArgumentCaptor.forClass(UpdateProfileRequest.class);
        verify(userService).updateCurrentUser(eq(USER_ID), requestCaptor.capture());
        assertThat(requestCaptor.getValue().isNicknamePresent()).isTrue();
        assertThat(requestCaptor.getValue().isAvatarIdPresent()).isFalse();
        assertThat(requestCaptor.getValue().getNickname()).isEqualTo("新昵称");
    }

    @Test
    void patchWithExplicitNullNicknameSkipsFieldValidation() throws Exception {
        when(userService.updateCurrentUser(eq(USER_ID), any())).thenReturn(userResponse());

        mockMvc.perform(patch("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":null}
                                """))
                .andExpect(status().isOk());

        verify(userService).updateCurrentUser(eq(USER_ID), any());
    }

    @Test
    void patchOnlyIgnoredFieldsKeepsPresenceFlagsFalse() throws Exception {
        when(userService.updateCurrentUser(eq(USER_ID), any()))
                .thenThrow(new BusinessException(ErrorCode.VALIDATION_ERROR, "请至少修改一项资料"));

        mockMvc.perform(patch("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"other","password":"x","id":"x"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.message").value("请至少修改一项资料"));

        ArgumentCaptor<UpdateProfileRequest> requestCaptor = ArgumentCaptor.forClass(UpdateProfileRequest.class);
        verify(userService).updateCurrentUser(eq(USER_ID), requestCaptor.capture());
        assertThat(requestCaptor.getValue().isNicknamePresent()).isFalse();
        assertThat(requestCaptor.getValue().isAvatarIdPresent()).isFalse();
    }

    @Test
    void patchEmptyBodyPassesNullToService() throws Exception {
        when(userService.updateCurrentUser(eq(USER_ID), isNull()))
                .thenThrow(new BusinessException(ErrorCode.VALIDATION_ERROR, "请至少修改一项资料"));

        mockMvc.perform(patch("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.message").value("请至少修改一项资料"));
    }

    @Test
    void patchFieldTypeMismatchReturns422() throws Exception {
        mockMvc.perform(patch("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":123}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.nickname").value("昵称格式不正确"));
    }

    @Test
    void unknownAvatarReturns422BeforeService() throws Exception {
        mockMvc.perform(patch("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avatarId":"dragon"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.fields.avatarId").value("头像不存在"));

        verify(userService, never()).updateCurrentUser(any(), any());
    }

    @Test
    void tooShortUsernameReturns422BeforeService() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"a","password":"123456"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.username").value("用户名至少需要 2 个字符"));

        verify(userService, never()).register(any());
    }

    @Test
    void tooShortPasswordReturns422BeforeService() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"demo","password":"12345"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.fields.password").value("密码至少需要 6 位"));

        verify(userService, never()).register(any());
    }

    private String bearerToken() {
        return "Bearer " + tokenProvider.issueToken(USER_ID, Set.of("USER"));
    }

    private UserResponse userResponse() {
        return new UserResponse(USER_ID, "demo", "小章鱼", "octopus", CREATED_AT, CREATED_AT);
    }
}
