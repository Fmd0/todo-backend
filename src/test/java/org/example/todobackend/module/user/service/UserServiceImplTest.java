package org.example.todobackend.module.user.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.user.convert.UserConverter;
import org.example.todobackend.module.user.dto.AuthResponse;
import org.example.todobackend.module.user.dto.LoginRequest;
import org.example.todobackend.module.user.dto.RegisterRequest;
import org.example.todobackend.module.user.dto.UpdateProfileRequest;
import org.example.todobackend.module.user.dto.UserResponse;
import org.example.todobackend.module.user.entity.User;
import org.example.todobackend.module.user.mapper.UserMapper;
import org.example.todobackend.module.user.security.PasswordHasher;
import org.example.todobackend.module.user.service.impl.UserServiceImpl;
import org.example.todobackend.security.jwt.JwtTokenProvider;
import org.example.todobackend.security.role.RoleCode;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    private static final String USER_ID = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
    private static final Instant NOW = Instant.parse("2026-11-25T01:00:00Z");

    @Mock
    private UserMapper userMapper;
    @Mock
    private PasswordHasher passwordHasher;
    @Mock
    private JwtTokenProvider tokenProvider;
    @Mock
    private UserRoleService userRoleService;

    private UserServiceImpl userService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), User.class);
    }

    @BeforeEach
    void setUp() {
        UserConverter converter = Mappers.getMapper(UserConverter.class);
        userService = new UserServiceImpl(
                userMapper, converter, passwordHasher, tokenProvider, userRoleService, Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(tokenProvider.issueToken(anyString(), anySet())).thenReturn("access-token");
    }

    @Test
    void registerCreatesUserWithDefaultsAndReturnsToken() {
        when(passwordHasher.hash("123456")).thenReturn("hashed-password");
        when(userMapper.insert(any(User.class))).thenReturn(1);

        AuthResponse response = userService.register(new RegisterRequest(" demo ", "123456"));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insert(userCaptor.capture());
        User inserted = userCaptor.getValue();

        assertThat(UUID.fromString(inserted.getId()).version()).isEqualTo(4);
        assertThat(inserted.getUsername()).isEqualTo("demo");
        assertThat(inserted.getPasswordHash()).isEqualTo("hashed-password");
        assertThat(inserted.getNickname()).isEqualTo("小章鱼");
        assertThat(inserted.getAvatarId()).isEqualTo("octopus");
        assertThat(inserted.getCreatedAt()).isEqualTo(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));
        assertThat(inserted.getUpdatedAt()).isEqualTo(inserted.getCreatedAt());

        assertThat(response.getAccessToken()).isEqualTo("access-token");
        assertThat(response.getUser().getId()).isEqualTo(inserted.getId());
        assertThat(response.getUser().getUsername()).isEqualTo("demo");
        assertThat(response.getUser().getNickname()).isEqualTo("小章鱼");
        assertThat(response.getUser().getAvatarId()).isEqualTo("octopus");
        assertThat(response.getUser().getCreatedAt()).isEqualTo(NOW);
        assertThat(response.getUser().getUpdatedAt()).isEqualTo(NOW);

        verify(userRoleService).assignDefaultRole(inserted.getId());
        verify(tokenProvider).issueToken(inserted.getId(), Set.of(RoleCode.USER.code()));
    }

    @Test
    void registerRejectsDuplicateUsernameBeforeInsert() {
        when(userMapper.exists(any())).thenReturn(true);

        assertThatThrownBy(() -> userService.register(new RegisterRequest("demo", "123456")))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.USERNAME_TAKEN);
                    assertThat(exception.getMessage()).isEqualTo("该用户名已被注册");
                    assertThat(exception.getErrorCode().status().value()).isEqualTo(409);
                });

        verify(userMapper, never()).insert(any(User.class));
        verify(userRoleService, never()).assignDefaultRole(anyString());
    }

    @Test
    void registerTranslatesConcurrentDuplicateKeyToConflict() {
        when(passwordHasher.hash("123456")).thenReturn("hashed-password");
        when(userMapper.exists(any())).thenReturn(false);
        when(userMapper.insert(any(User.class))).thenThrow(new DuplicateKeyException("duplicate"));

        assertThatThrownBy(() -> userService.register(new RegisterRequest("demo", "123456")))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.USERNAME_TAKEN));

        verify(userRoleService, never()).assignDefaultRole(anyString());
    }

    @Test
    void registerValidatesRequiredFields() {
        assertThatThrownBy(() -> userService.register(null))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(exception.getMessage()).isEqualTo("请输入用户名");
                    assertThat(exception.getFields())
                            .containsEntry("username", "请输入用户名")
                            .containsEntry("password", "请输入密码");
                });

        verify(userMapper, never()).exists(any());
    }

    @Test
    void loginReturnsNewTokenWithoutUpdatingUser() {
        when(userMapper.selectOne(any())).thenReturn(existingUser());
        when(passwordHasher.matches("123456", "hashed-password")).thenReturn(true);
        when(userRoleService.findRoleCodes(USER_ID)).thenReturn(Set.of(RoleCode.USER.code()));

        AuthResponse response = userService.login(new LoginRequest(" demo ", "123456"));

        assertThat(response.getAccessToken()).isEqualTo("access-token");
        assertThat(response.getUser().getId()).isEqualTo(USER_ID);
        assertThat(response.getUser().getUpdatedAt()).isEqualTo(NOW);
        verify(userMapper, never()).update(any(), any());
        verify(userMapper, never()).insert(any(User.class));
        verify(tokenProvider).issueToken(USER_ID, Set.of(RoleCode.USER.code()));
    }

    @Test
    void loginRejectsUserWithoutRoles() {
        when(userMapper.selectOne(any())).thenReturn(existingUser());
        when(passwordHasher.matches("123456", "hashed-password")).thenReturn(true);
        when(userRoleService.findRoleCodes(USER_ID)).thenReturn(Set.of());

        assertThatThrownBy(() -> userService.login(new LoginRequest("demo", "123456")))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INTERNAL_ERROR));

        verify(tokenProvider, never()).issueToken(anyString(), anySet());
    }

    @Test
    void loginWithUnknownUsernameAndWrongPasswordReturnTheSameError() {
        when(userMapper.selectOne(any())).thenReturn(null);
        BusinessException unknownUser = catchInvalidCredentials(() ->
                userService.login(new LoginRequest("demo", "wrong-password")));
        verify(passwordHasher).matchesDummy("wrong-password");

        when(userMapper.selectOne(any())).thenReturn(existingUser());
        when(passwordHasher.matches("wrong-password", "hashed-password")).thenReturn(false);
        BusinessException wrongPassword = catchInvalidCredentials(() ->
                userService.login(new LoginRequest("demo", "wrong-password")));

        assertThat(unknownUser.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        assertThat(wrongPassword.getErrorCode()).isEqualTo(unknownUser.getErrorCode());
        assertThat(wrongPassword.getMessage()).isEqualTo(unknownUser.getMessage());
        assertThat(unknownUser.getMessage()).isEqualTo("用户名或密码错误");
    }

    @Test
    void loginDoesNotApplyRegistrationUsernameRules() {
        when(userMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> userService.login(new LoginRequest("a", "123456")))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));

        verify(userMapper).selectOne(any());
    }

    @Test
    void loginTreatsWhitespaceOnlyPasswordAsNonEmpty() {
        when(userMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> userService.login(new LoginRequest("demo", "   ")))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));

        verify(passwordHasher).matchesDummy("   ");
    }

    @Test
    void getCurrentUserReturnsUser() {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());

        UserResponse response = userService.getCurrentUser(USER_ID);

        assertThat(response.getId()).isEqualTo(USER_ID);
        assertThat(response.getUsername()).isEqualTo("demo");
        assertThat(response.getNickname()).isEqualTo("小章鱼");
        assertThat(response.getAvatarId()).isEqualTo("octopus");
        verify(userMapper, never()).update(any(), any());
    }

    @Test
    void getCurrentUserRejectsMissingUser() {
        when(userMapper.selectById(USER_ID)).thenReturn(null);

        assertThatThrownBy(() -> userService.getCurrentUser(USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

        assertThatThrownBy(() -> userService.getCurrentUser(" "))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    @Test
    void lockUserLocksExistingUserRow() {
        when(userMapper.lockById(USER_ID)).thenReturn(USER_ID);

        userService.lockUser(USER_ID);

        verify(userMapper).lockById(USER_ID);
    }

    @Test
    void lockUserRejectsMissingOrBlankUser() {
        when(userMapper.lockById(USER_ID)).thenReturn(null);

        assertThatThrownBy(() -> userService.lockUser(USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

        assertThatThrownBy(() -> userService.lockUser(" "))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

        verify(userMapper).lockById(USER_ID);
    }

    @Test
    void updateNicknameRefreshesUpdatedAt() {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());
        when(userMapper.update(isNull(), any())).thenReturn(1);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setNickname(" 新昵称 ");

        UserResponse response = userService.updateCurrentUser(USER_ID, request);

        assertThat(response.getNickname()).isEqualTo("新昵称");
        assertThat(response.getAvatarId()).isEqualTo("octopus");
        assertThat(response.getUpdatedAt()).isAfter(NOW);
        assertThat(response.getCreatedAt()).isEqualTo(NOW);
        verify(userMapper).update(isNull(), any());
    }

    @Test
    void updateAvatarRefreshesUpdatedAt() {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());
        when(userMapper.update(isNull(), any())).thenReturn(1);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setAvatarId("fox");

        UserResponse response = userService.updateCurrentUser(USER_ID, request);

        assertThat(response.getNickname()).isEqualTo("小章鱼");
        assertThat(response.getAvatarId()).isEqualTo("fox");
        assertThat(response.getUpdatedAt()).isAfter(NOW);
    }

    @Test
    void updateBothFieldsRefreshesUpdatedAt() {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());
        when(userMapper.update(isNull(), any())).thenReturn(1);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setNickname("章鱼哥");
        request.setAvatarId("whale");

        UserResponse response = userService.updateCurrentUser(USER_ID, request);

        assertThat(response.getNickname()).isEqualTo("章鱼哥");
        assertThat(response.getAvatarId()).isEqualTo("whale");
        assertThat(response.getUpdatedAt()).isAfter(NOW);
    }

    @Test
    void updateWithoutActualChangeDoesNotRefreshUpdatedAt() {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setNickname(" 小章鱼 ");
        request.setAvatarId("octopus");

        UserResponse response = userService.updateCurrentUser(USER_ID, request);

        assertThat(response.getNickname()).isEqualTo("小章鱼");
        assertThat(response.getUpdatedAt()).isEqualTo(NOW);
        verify(userMapper, never()).update(any(), any());
    }

    @Test
    void updateEmptyRequestIsRejected() {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());

        assertThatThrownBy(() -> userService.updateCurrentUser(USER_ID, new UpdateProfileRequest()))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(exception.getMessage()).isEqualTo("请至少修改一项资料");
                });

        verify(userMapper, never()).update(any(), any());
    }

    @Test
    void updateRequestWithOnlyIgnoredFieldsIsRejected() throws Exception {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());
        UpdateProfileRequest request = new ObjectMapper().readValue("""
                {
                  "username": "other",
                  "password": "new-password",
                  "id": "other-id",
                  "createdAt": "2026-11-25T01:00:00.000Z",
                  "updatedAt": "2026-11-25T01:00:00.000Z"
                }
                """, UpdateProfileRequest.class);

        assertThatThrownBy(() -> userService.updateCurrentUser(USER_ID, request))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getMessage()).isEqualTo("请至少修改一项资料"));

        verify(userMapper, never()).update(any(), any());
    }

    @Test
    void updateRejectsMissingUser() {
        when(userMapper.selectById(USER_ID)).thenReturn(null);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setNickname("新昵称");

        assertThatThrownBy(() -> userService.updateCurrentUser(USER_ID, request))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    @Test
    void updateForcesUpdatedAtToAdvanceWhenClockDoesNotMove() {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());
        when(userMapper.update(isNull(), any())).thenReturn(1);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setNickname("新昵称");

        UserResponse response = userService.updateCurrentUser(USER_ID, request);

        assertThat(response.getUpdatedAt()).isEqualTo(NOW.plusMillis(1));
    }

    private User existingUser() {
        User user = new User();
        user.setId(USER_ID);
        user.setUsername("demo");
        user.setPasswordHash("hashed-password");
        user.setNickname("小章鱼");
        user.setAvatarId("octopus");
        LocalDateTime timestamp = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);
        user.setCreatedAt(timestamp);
        user.setUpdatedAt(timestamp);
        return user;
    }

    private BusinessException catchInvalidCredentials(Runnable action) {
        try {
            action.run();
            throw new AssertionError("expected BusinessException");
        } catch (BusinessException exception) {
            return exception;
        }
    }
}
