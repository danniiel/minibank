package com.minibank.account.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repositorio para gestionar eventos procesados (idempotencia)
 */
@Repository
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, Long> {
    
    /**
     * Verifica si un evento ya fue procesado
     */
    boolean existsByEventId(String eventId);
}
