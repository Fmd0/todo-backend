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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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

    private UserServiceImpl userService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), User.class);
    }

    @BeforeEach
    void setUp() {
        UserConverter converter = Mappers.getMapper(UserConverter.class);
        userService = new UserServiceImpl(
                userMapper, converter, passwordHasher, tokenProvider, Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(tokenProvider.issueToken(anyString())).thenReturn("access-token");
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

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.user().id()).isEqualTo(inserted.getId());
        assertThat(response.user().username()).isEqualTo("demo");
        assertThat(response.user().nickname()).isEqualTo("小章鱼");
        assertThat(response.user().avatarId()).isEqualTo("octopus");
        assertThat(response.user().createdAt()).isEqualTo(NOW);
        assertThat(response.user().updatedAt()).isEqualTo(NOW);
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
    }

    @Test
    void registerTranslatesConcurrentDuplicateKeyToConflict() {
        when(passwordHasher.hash("123456")).thenReturn("hashed-password");
        when(userMapper.exists(any())).thenReturn(false);
        when(userMapper.insert(any(User.class))).thenThrow(new DuplicateKeyException("duplicate"));

        assertThatThrownBy(() -> userService.register(new RegisterRequest("demo", "123456")))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.USERNAME_TAKEN));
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
    void registerValidatesUsernameAndPasswordRules() {
        assertThatThrownBy(() -> userService.register(new RegisterRequest("a", "123456")))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getFields()).containsEntry("username", "用户名至少需要 2 个字符"));

        assertThatThrownBy(() -> userService.register(new RegisterRequest("demo", "12345")))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getFields()).containsEntry("password", "密码至少需要 6 位"));
    }

    @Test
    void loginReturnsNewTokenWithoutUpdatingUser() {
        when(userMapper.selectOne(any())).thenReturn(existingUser());
        when(passwordHasher.matches("123456", "hashed-password")).thenReturn(true);

        AuthResponse response = userService.login(new LoginRequest(" demo ", "123456"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.user().id()).isEqualTo(USER_ID);
        assertThat(response.user().updatedAt()).isEqualTo(NOW);
        verify(userMapper, never()).update(any(), any());
        verify(userMapper, never()).insert(any(User.class));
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
    void loginOnlyChecksNonEmptyFields() {
        assertThatThrownBy(() -> userService.login(new LoginRequest("   ", "123456")))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(exception.getFields()).containsEntry("username", "请输入用户名");
                });

        assertThatThrownBy(() -> userService.login(new LoginRequest("demo", "")))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(exception.getFields()).containsEntry("password", "请输入密码");
                });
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

        assertThat(response.id()).isEqualTo(USER_ID);
        assertThat(response.username()).isEqualTo("demo");
        assertThat(response.nickname()).isEqualTo("小章鱼");
        assertThat(response.avatarId()).isEqualTo("octopus");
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

        assertThat(response.nickname()).isEqualTo("新昵称");
        assertThat(response.avatarId()).isEqualTo("octopus");
        assertThat(response.updatedAt()).isAfter(NOW);
        assertThat(response.createdAt()).isEqualTo(NOW);
        verify(userMapper).update(isNull(), any());
    }

    @Test
    void updateAvatarRefreshesUpdatedAt() {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());
        when(userMapper.update(isNull(), any())).thenReturn(1);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setAvatarId("fox");

        UserResponse response = userService.updateCurrentUser(USER_ID, request);

        assertThat(response.nickname()).isEqualTo("小章鱼");
        assertThat(response.avatarId()).isEqualTo("fox");
        assertThat(response.updatedAt()).isAfter(NOW);
    }

    @Test
    void updateBothFieldsRefreshesUpdatedAt() {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());
        when(userMapper.update(isNull(), any())).thenReturn(1);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setNickname("章鱼哥");
        request.setAvatarId("whale");

        UserResponse response = userService.updateCurrentUser(USER_ID, request);

        assertThat(response.nickname()).isEqualTo("章鱼哥");
        assertThat(response.avatarId()).isEqualTo("whale");
        assertThat(response.updatedAt()).isAfter(NOW);
    }

    @Test
    void updateWithoutActualChangeDoesNotRefreshUpdatedAt() {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setNickname(" 小章鱼 ");
        request.setAvatarId("octopus");

        UserResponse response = userService.updateCurrentUser(USER_ID, request);

        assertThat(response.nickname()).isEqualTo("小章鱼");
        assertThat(response.updatedAt()).isEqualTo(NOW);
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
    void updateRejectsInvalidNickname() {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());

        UpdateProfileRequest nullNickname = new UpdateProfileRequest();
        nullNickname.setNickname(null);
        assertThatThrownBy(() -> userService.updateCurrentUser(USER_ID, nullNickname))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getFields()).containsEntry("nickname", "昵称不能为空"));

        UpdateProfileRequest longNickname = new UpdateProfileRequest();
        longNickname.setNickname("a".repeat(17));
        assertThatThrownBy(() -> userService.updateCurrentUser(USER_ID, longNickname))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getFields()).containsEntry("nickname", "昵称最多 16 个字符"));

        UpdateProfileRequest controlNickname = new UpdateProfileRequest();
        controlNickname.setNickname("小\u0000章鱼");
        assertThatThrownBy(() -> userService.updateCurrentUser(USER_ID, controlNickname))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getFields()).containsEntry("nickname", "昵称不能包含控制字符"));
    }

    @Test
    void updateRejectsUnknownAvatar() {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setAvatarId("dragon");

        assertThatThrownBy(() -> userService.updateCurrentUser(USER_ID, request))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getFields()).containsEntry("avatarId", "头像不存在"));

        verify(userMapper, never()).update(any(), any());
    }

    @Test
    void updateReportsBothInvalidFieldsWithoutWriting() {
        when(userMapper.selectById(USER_ID)).thenReturn(existingUser());
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setNickname("a".repeat(17));
        request.setAvatarId("dragon");

        assertThatThrownBy(() -> userService.updateCurrentUser(USER_ID, request))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getMessage()).isEqualTo("昵称最多 16 个字符");
                    assertThat(exception.getFields())
                            .containsEntry("nickname", "昵称最多 16 个字符")
                            .containsEntry("avatarId", "头像不存在");
                });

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

        assertThat(response.updatedAt()).isEqualTo(NOW.plusMillis(1));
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
