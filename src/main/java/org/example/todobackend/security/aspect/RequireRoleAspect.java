package org.example.todobackend.security.aspect;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.example.todobackend.security.annotation.RequireRole;
import org.example.todobackend.security.role.RoleCode;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * 通过 Spring AOP 校验 Controller 方法上的 {@link RequireRole} 注解。
 */
@Aspect
@Component
public class RequireRoleAspect {

    /**
     * 在目标方法执行前校验当前用户是否具备所需角色。
     *
     * @param joinPoint   目标方法连接点
     * @param requireRole 目标方法上的角色注解
     * @return 目标方法返回值
     * @throws Throwable 目标方法抛出的异常或角色不足时的访问拒绝异常
     */
    @Around("@annotation(requireRole)")
    public Object checkRole(ProceedingJoinPoint joinPoint, RequireRole requireRole) throws Throwable {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!hasRole(authentication, requireRole.value())) {
            throw new AccessDeniedException("没有访问权限");
        }
        return joinPoint.proceed();
    }

    private boolean hasRole(Authentication authentication, RoleCode roleCode) {
        if (authentication == null || !authentication.isAuthenticated()
            || authentication instanceof AnonymousAuthenticationToken) {
            return false;
        }
        String requiredAuthority = roleCode.authority();
        return authentication.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .anyMatch(requiredAuthority::equals);
    }
}
