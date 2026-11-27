package org.example.todobackend.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 开启定时任务；专注超时扫描 Bean 由 app.focus.timeout-scan.enabled 控制。
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
