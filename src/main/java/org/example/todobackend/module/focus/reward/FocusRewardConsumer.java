package org.example.todobackend.module.focus.reward;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.example.todobackend.module.focus.outbox.FocusSettledEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 专注奖励 Kafka 消费者；数据库事务成功后才手动 ack。
 */
@Slf4j
@Component
public class FocusRewardConsumer {

    private final ObjectMapper objectMapper;
    private final FocusRewardConsumerService consumerService;

    public FocusRewardConsumer(ObjectMapper objectMapper,
                               FocusRewardConsumerService consumerService) {
        this.objectMapper = objectMapper;
        this.consumerService = consumerService;
    }

    @KafkaListener(
            topics = "${app.focus.kafka.topic:focus.settled}",
            groupId = "${app.focus.kafka.consumer-group:focus-reward-consumer}")
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        FocusSettledEvent event;
        try {
            event = objectMapper.readValue(record.value(), FocusSettledEvent.class);
        } catch (Exception exception) {
            log.warn("focus reward malformed event skipped, offset={}", record.offset(), exception);
            acknowledgment.acknowledge();
            return;
        }
        if (event.schemaVersion() != 1
                || event.deltaSeconds() <= 0
                || !StringUtils.hasText(event.eventId())
                || !StringUtils.hasText(event.userId())
                || !StringUtils.hasText(event.sessionId())
                || event.settledAt() == null) {
            log.warn("focus reward invalid event skipped, eventId={}", event.eventId());
            acknowledgment.acknowledge();
            return;
        }
        try {
            consumerService.handle(event);
            acknowledgment.acknowledge();
        } catch (Exception exception) {
            log.error("focus reward consume failed, eventId={}", event.eventId(), exception);
        }
    }
}
