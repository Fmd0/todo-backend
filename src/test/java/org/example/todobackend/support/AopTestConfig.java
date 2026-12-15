package org.example.todobackend.support;

import org.example.todobackend.security.aspect.RequireRoleAspect;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Import;

/**
 * WebMvc 切片测试中启用 Spring AOP 并导入角色切面。
 */
@TestConfiguration
@EnableAspectJAutoProxy
@Import(RequireRoleAspect.class)
public class AopTestConfig {
}
