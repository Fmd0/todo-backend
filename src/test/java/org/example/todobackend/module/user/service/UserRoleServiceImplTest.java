package org.example.todobackend.module.user.service;

import org.example.todobackend.common.exception.BusinessException;
import org.example.todobackend.common.exception.ErrorCode;
import org.example.todobackend.module.user.entity.Role;
import org.example.todobackend.module.user.entity.UserRole;
import org.example.todobackend.module.user.mapper.RoleMapper;
import org.example.todobackend.module.user.mapper.UserRoleMapper;
import org.example.todobackend.module.user.service.impl.UserRoleServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserRoleServiceImplTest {

    private static final String USER_ID = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
    private static final String ROLE_ID = "00000000-0000-4000-8000-000000000001";
    private static final Instant NOW = Instant.parse("2026-11-25T01:00:00Z");

    @Mock
    private RoleMapper roleMapper;
    @Mock
    private UserRoleMapper userRoleMapper;

    private UserRoleServiceImpl userRoleService;

    @BeforeEach
    void setUp() {
        userRoleService = new UserRoleServiceImpl(
                roleMapper, userRoleMapper, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void assignDefaultRoleInsertsUserRole() {
        Role role = new Role();
        role.setId(ROLE_ID);
        role.setCode("USER");
        when(roleMapper.selectByCode("USER")).thenReturn(role);
        when(userRoleMapper.insert(any(UserRole.class))).thenReturn(1);

        userRoleService.assignDefaultRole(USER_ID);

        ArgumentCaptor<UserRole> captor = ArgumentCaptor.forClass(UserRole.class);
        verify(userRoleMapper).insert(captor.capture());
        UserRole inserted = captor.getValue();
        assertThat(UUID.fromString(inserted.getId()).version()).isEqualTo(4);
        assertThat(inserted.getUserId()).isEqualTo(USER_ID);
        assertThat(inserted.getRoleId()).isEqualTo(ROLE_ID);
        assertThat(inserted.getCreatedAt()).isEqualTo(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));
        assertThat(inserted.getUpdatedAt()).isEqualTo(inserted.getCreatedAt());
    }

    @Test
    void assignDefaultRoleRejectsMissingDefaultRole() {
        when(roleMapper.selectByCode("USER")).thenReturn(null);

        assertThatThrownBy(() -> userRoleService.assignDefaultRole(USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INTERNAL_ERROR));

        verify(userRoleMapper, never()).insert(any(UserRole.class));
    }

    @Test
    void assignDefaultRoleRejectsUnsuccessfulInsert() {
        Role role = new Role();
        role.setId(ROLE_ID);
        when(roleMapper.selectByCode("USER")).thenReturn(role);
        when(userRoleMapper.insert(any(UserRole.class))).thenReturn(0);

        assertThatThrownBy(() -> userRoleService.assignDefaultRole(USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INTERNAL_ERROR));
    }

    @Test
    void findRoleCodesReturnsRoleCodes() {
        when(userRoleMapper.selectRoleCodesByUserId(USER_ID)).thenReturn(List.of("USER"));

        assertThat(userRoleService.findRoleCodes(USER_ID)).containsExactly("USER");
    }
}
