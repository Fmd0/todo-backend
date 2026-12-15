package org.example.todobackend.security.annotation;

import org.example.todobackend.security.role.RoleCode;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明访问目标方法所需的角色，仅支持标注在方法上。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireRole {

    /**
     * 访问该方法所需的角色。
     *
     * @return 角色编码
     */
    RoleCode value();
}
