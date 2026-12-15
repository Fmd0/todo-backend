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
import org.example.todobackend.module.user.service.UserRoleService;
import org.example.todobackend.module.user.service.UserService;
import org.example.todobackend.security.jwt.JwtTokenProvider;
import org.example.todobackend.security.role.RoleCode;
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
import java.util.Set;
import java.util.UUID;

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

    private final UserRoleService userRoleService;

    private final Clock clock;

    public UserServiceImpl(UserMapper userMapper, UserConverter userConverter, PasswordHasher passwordHasher,
                           JwtTokenProvider tokenProvider, UserRoleService userRoleService, Clock clock) {
        this.userMapper = userMapper;
        this.userConverter = userConverter;
        this.passwordHasher = passwordHasher;
        this.tokenProvider = tokenProvider;
        this.userRoleService = userRoleService;
        this.clock = clock;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AuthResponse register(RegisterRequest request) {
        requireBody(request);
        String username = request.getUsername() == null ? null : request.getUsername().strip();
        String password = request.getPassword();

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
            // 并发注册同名用户时由唯一索引兜底。
            throw new BusinessException(ErrorCode.USERNAME_TAKEN, ErrorCode.USERNAME_TAKEN.message());
        }

        // 与用户记录处于同一事务，角色写入失败时注册整体回滚。
        userRoleService.assignDefaultRole(user.getId());

        log.info("user registered, userId={}", user.getId());
        return new AuthResponse(tokenProvider.issueToken(user.getId(), Set.of(RoleCode.USER.code())),
                                userConverter.toResponse(user));
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        requireBody(request);
        String username = request.getUsername() == null ? null : request.getUsername().strip();
        String password = request.getPassword();

        User user = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getUsername, username));
        if (user == null) {
            passwordHasher.matchesDummy(password);
            throw invalidCredentials();
        }
        if (!passwordHasher.matches(password, user.getPasswordHash())) {
            throw invalidCredentials();
        }

        Set<String> roleCodes = userRoleService.findRoleCodes(user.getId());
        if (roleCodes.isEmpty()) {
            log.error("user has no roles, userId={}", user.getId());
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.message());
        }

        log.info("user logged in, userId={}", user.getId());
        return new AuthResponse(tokenProvider.issueToken(user.getId(), roleCodes), userConverter.toResponse(user));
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
        if (request == null || (!request.isNicknamePresent() && !request.isAvatarIdPresent())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, NOTHING_TO_UPDATE_MESSAGE);
        }

        String nickname = null;
        String avatarId = null;
        boolean nicknameChanged = false;
        boolean avatarIdChanged = false;

        if (request.isNicknamePresent()) {
            nickname = request.getNickname() == null ? null : request.getNickname().strip();
            nicknameChanged = nickname != null && !nickname.equals(user.getNickname());
        }
        if (request.isAvatarIdPresent()) {
            avatarId = request.getAvatarId();
            avatarIdChanged = avatarId != null && !avatarId.equals(user.getAvatarId());
        }

        if (!nicknameChanged && !avatarIdChanged) {
            return userConverter.toResponse(user);
        }

        LocalDateTime updatedAt = nextUpdatedAt(user.getUpdatedAt());
        LambdaUpdateWrapper<User> updateWrapper = Wrappers.<User>lambdaUpdate().eq(User::getId, user.getId());
        if (nicknameChanged) {
            updateWrapper.set(User::getNickname, nickname);
        }
        if (avatarIdChanged) {
            updateWrapper.set(User::getAvatarId, avatarId);
        }
        updateWrapper.set(User::getUpdatedAt, updatedAt);

        int updatedRows = userMapper.update(null, updateWrapper);
        if (updatedRows == 0) {
            // 用户被并发删除时按令牌失效处理。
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

    private void requireBody(Object request) {
        if (request == null) {
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("username", "请输入用户名");
            fields.put("password", "请输入密码");
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "请输入用户名", fields);
        }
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

    private BusinessException invalidCredentials() {
        return new BusinessException(ErrorCode.INVALID_CREDENTIALS, INVALID_CREDENTIALS_MESSAGE);
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
    }

    private LocalDateTime nextUpdatedAt(LocalDateTime current) {
        LocalDateTime candidate = now();
        if (!candidate.isAfter(current)) {
            return current.plusNanos(MIN_UPDATED_AT_ADVANCE_MILLIS * 1_000_000L);
        }
        return candidate;
    }
}
