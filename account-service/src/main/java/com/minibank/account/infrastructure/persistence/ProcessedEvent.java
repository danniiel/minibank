package com.minibank.account.infrastructure.persistence;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Entidad para garantizar idempotencia.
 * Almacena los IDs de eventos/transacciones ya procesados.
 */
@Entity
@Table(
    name = "processed_events",
    uniqueConstraints = @UniqueConstraint(columnNames = "event_id"),
    indexes = @Index(name = "idx_event_id", columnList = "event_id")
)
@Data
@NoArgsConstructor
public class ProcessedEvent {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "event_id", nullable = false, unique = true)
    private String eventId;
    
    @Column(name = "event_type", nullable = false)
    private String eventType;
    
    @Column(name = "processed_at", nullable = false)
    private LocalDateTime processedAt;
    
    @Column(name = "result", columnDefinition = "TEXT")
    private String result;
    
    public ProcessedEvent(String eventId, String eventType) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.processedAt = LocalDateTime.now();
    }
    
    public ProcessedEvent(String eventId, String eventType, String result) {
        this(eventId, eventType);
        this.result = result;
    }
}
