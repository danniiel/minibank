package com.minibank.account.domain.event;

import java.time.LocalDateTime;

/**
 * Interfaz base para todos los eventos de dominio
 */
public interface DomainEvent {


    /**
     * Momento en que ocurrió el evento
     */
    LocalDateTime occurredOn();
    
    /**
     * Tipo del evento
     */
    String eventType();
}
