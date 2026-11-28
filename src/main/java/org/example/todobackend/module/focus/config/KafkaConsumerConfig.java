package org.example.todobackend.module.focus.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;

/**
 * 开启 Kafka 监听；连接与序列化由 Spring Boot 配置。
 */
@Configuration
@EnableKafka
public class KafkaConsumerConfig {
}
