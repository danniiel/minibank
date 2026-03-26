package com.minibank.account.infrastructure.kafka;

import com.minibank.account.domain.event.DomainEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class KafkaEventPublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    private static final String TOPIC = "account-events";

    public void publish(DomainEvent event) {
        try {
            log.info("Publicando evento: {} a topic: {}", event.eventType(), TOPIC);
            kafkaTemplate.send(TOPIC, event.eventType(), event);
            log.info("Evento publicado exitosamente");
        } catch (Exception e) {
            log.error("Error publicando evento: {}", event.eventType(), e);
            throw new RuntimeException("Error publicando evento a Kafka", e);
        }
    }
}
