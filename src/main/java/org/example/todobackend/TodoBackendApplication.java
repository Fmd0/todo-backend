package org.example.todobackend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

/**
 * 应用启动类。
 *
 * <p>用户模块使用自定义 JWT 认证，不需要 Spring Boot 自动生成的内存用户，
 * 因此排除 {@link UserDetailsServiceAutoConfiguration}。</p>
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class TodoBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(TodoBackendApplication.class, args);
    }
}
