package org.example.todobackend.module.user.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.user.entity.Role;
import org.example.todobackend.module.user.entity.UserRole;
import org.example.todobackend.module.user.mapper.RoleMapper;
import org.example.todobackend.module.user.mapper.UserRoleMapper;
import org.example.todobackend.module.user.service.UserRoleService;
import org.example.todobackend.security.role.RoleCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 用户角色关系服务实现。
 */
@Slf4j
@Service
public class UserRoleServiceImpl implements UserRoleService {

    private final RoleMapper roleMapper;

    private final UserRoleMapper userRoleMapper;

    private final Clock clock;

    public UserRoleServiceImpl(RoleMapper roleMapper, UserRoleMapper userRoleMapper, Clock clock) {
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.clock = clock;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignDefaultRole(String userId) {
        Role role = roleMapper.selectByCode(RoleCode.USER.code());
        if (role == null) {
            log.error("default role missing, roleCode={}", RoleCode.USER.code());
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.message());
        }
        LocalDateTime now = now();
        UserRole userRole = new UserRole();
        userRole.setId(UUID.randomUUID().toString());
        userRole.setUserId(userId);
        userRole.setRoleId(role.getId());
        userRole.setCreatedAt(now);
        userRole.setUpdatedAt(now);
        int insertedRows = userRoleMapper.insert(userRole);
        if (insertedRows != 1) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.message());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Set<String> findRoleCodes(String userId) {
        return new LinkedHashSet<>(userRoleMapper.selectRoleCodesByUserId(userId));
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
    }
}
