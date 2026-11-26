package org.example.todobackend.module.user.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.user.constant.UserConstants;
import org.example.todobackend.module.user.convert.UserConverter;
import org.example.todobackend.module.user.dto.AuthResponse;
import org.example.todobackend.module.user.dto.LoginRequest;
import org.example.todobackend.module.user.dto.RegisterRequest;
import org.example.todobackend.module.user.dto.UpdateProfileRequest;
import org.example.todobackend.module.user.dto.UserResponse;
import org.example.todobackend.module.user.entity.User;
import org.example.todobackend.module.user.mapper.UserMapper;
import org.example.todobackend.module.user.security.PasswordHasher;
import org.example.todobackend.module.user.service.UserService;
import org.example.todobackend.module.user.validation.UserFieldRules;
import org.example.todobackend.security.jwt.JwtTokenProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 用户模块业务实现。
 */
@Slf4j
@Service
public class UserServiceImpl implements UserService {

    private static final String INVALID_CREDENTIALS_MESSAGE = "用户名或密码错误";
    private static final String UNAUTHORIZED_MESSAGE = "登录已失效，请重新登录";
    private static final String NOTHING_TO_UPDATE_MESSAGE = "请至少修改一项资料";
    private static final long MIN_UPDATED_AT_ADVANCE_MILLIS = 1L;

    private final UserMapper userMapper;
    private final UserConverter userConverter;
    private final PasswordHasher passwordHasher;
    private final JwtTokenProvider tokenProvider;
    private final Clock clock;

    public UserServiceImpl(UserMapper userMapper,
                           UserConverter userConverter,
                           PasswordHasher passwordHasher,
                           JwtTokenProvider tokenProvider,
                           Clock clock) {
        this.userMapper = userMapper;
        this.userConverter = userConverter;
        this.passwordHasher = passwordHasher;
        this.tokenProvider = tokenProvider;
        this.clock = clock;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AuthResponse register(RegisterRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        String username = UserFieldRules.registrationUsername(
                request == null ? null : request.username(), errors);
        String password = UserFieldRules.registrationPassword(
                request == null ? null : request.password(), errors);
        throwIfErrors(errors);

        if (userMapper.exists(Wrappers.<User>lambdaQuery().eq(User::getUsername, username))) {
            throw new BusinessException(ErrorCode.USERNAME_TAKEN, ErrorCode.USERNAME_TAKEN.message());
        }

        LocalDateTime now = now();
        User user = new User();
        user.setId(UUID.randomUUID().toString());
        user.setUsername(username);
        user.setPasswordHash(passwordHasher.hash(password));
        user.setNickname(UserConstants.DEFAULT_NICKNAME);
        user.setAvatarId(UserConstants.DEFAULT_AVATAR_ID);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);

        try {
            int insertedRows = userMapper.insert(user);
            if (insertedRows != 1) {
                throw new BusinessException(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.message());
            }
        } catch (DuplicateKeyException exception) {
            // 并发注册同一用户名时，唯一索引保证只有一个请求成功。
            throw new BusinessException(ErrorCode.USERNAME_TAKEN, ErrorCode.USERNAME_TAKEN.message());
        }

        log.info("user registered, userId={}", user.getId());
        return new AuthResponse(tokenProvider.issueToken(user.getId()), userConverter.toResponse(user));
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        String username = UserFieldRules.loginUsername(
                request == null ? null : request.username(), errors);
        String password = UserFieldRules.loginPassword(
                request == null ? null : request.password(), errors);
        throwIfErrors(errors);

        User user = userMapper.selectOne(
                Wrappers.<User>lambdaQuery().eq(User::getUsername, username));
        if (user == null) {
            passwordHasher.matchesDummy(password);
            throw invalidCredentials();
        }
        if (!passwordHasher.matches(password, user.getPasswordHash())) {
            throw invalidCredentials();
        }

        log.info("user logged in, userId={}", user.getId());
        return new AuthResponse(tokenProvider.issueToken(user.getId()), userConverter.toResponse(user));
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(String userId) {
        return userConverter.toResponse(requireUser(userId));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockUser(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, UNAUTHORIZED_MESSAGE);
        }
        String lockedId = userMapper.lockById(userId);
        if (lockedId == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, UNAUTHORIZED_MESSAGE);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserResponse updateCurrentUser(String userId, UpdateProfileRequest request) {
        User user = requireUser(userId);
        if (request == null
                || (!request.isNicknamePresent() && !request.isAvatarIdPresent())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, NOTHING_TO_UPDATE_MESSAGE);
        }

        Map<String, String> errors = new LinkedHashMap<>();
        String nickname = null;
        String avatarId = null;
        boolean nicknameChanged = false;
        boolean avatarIdChanged = false;

        if (request.isNicknamePresent()) {
            nickname = UserFieldRules.nickname(request.getNickname(), errors);
            nicknameChanged = nickname != null && !nickname.equals(user.getNickname());
        }
        if (request.isAvatarIdPresent()) {
            avatarId = UserFieldRules.avatarId(request.getAvatarId(), errors);
            avatarIdChanged = avatarId != null && !avatarId.equals(user.getAvatarId());
        }
        throwIfErrors(errors);

        if (!nicknameChanged && !avatarIdChanged) {
            return userConverter.toResponse(user);
        }

        LocalDateTime updatedAt = nextUpdatedAt(user.getUpdatedAt());
        LambdaUpdateWrapper<User> updateWrapper = Wrappers.<User>lambdaUpdate()
                .eq(User::getId, user.getId());
        if (nicknameChanged) {
            updateWrapper.set(User::getNickname, nickname);
        }
        if (avatarIdChanged) {
            updateWrapper.set(User::getAvatarId, avatarId);
        }
        updateWrapper.set(User::getUpdatedAt, updatedAt);

        int updatedRows = userMapper.update(null, updateWrapper);
        if (updatedRows == 0) {
            // 极端情况下用户被并发删除；本期不提供删除接口，仍按令牌失效处理。
            throw new BusinessException(ErrorCode.UNAUTHORIZED, UNAUTHORIZED_MESSAGE);
        }

        if (nicknameChanged) {
            user.setNickname(nickname);
        }
        if (avatarIdChanged) {
            user.setAvatarId(avatarId);
        }
        user.setUpdatedAt(updatedAt);

        log.info("user profile updated, userId={}", user.getId());
        return userConverter.toResponse(user);
    }

    private User requireUser(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, UNAUTHORIZED_MESSAGE);
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, UNAUTHORIZED_MESSAGE);
        }
        return user;
    }

    private void throwIfErrors(Map<String, String> errors) {
        if (!errors.isEmpty()) {
            String message = errors.values().iterator().next();
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, message, errors);
        }
    }

    private BusinessException invalidCredentials() {
        return new BusinessException(ErrorCode.INVALID_CREDENTIALS, INVALID_CREDENTIALS_MESSAGE);
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
    }

    /**
     * 保证实际发生修改时 updatedAt 一定前进，即使两次写入发生在同一毫秒。
     */
    private LocalDateTime nextUpdatedAt(LocalDateTime current) {
        LocalDateTime candidate = now();
        if (!candidate.isAfter(current)) {
            return current.plusNanos(MIN_UPDATED_AT_ADVANCE_MILLIS * 1_000_000L);
        }
        return candidate;
    }
}
