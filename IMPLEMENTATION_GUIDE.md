# Guía de Implementación - Código Restante

## AccountService (Servicio de Aplicación)

Crear: `account-service/src/main/java/com/minibank/account/application/service/AccountService.java`

```java
package com.minibank.account.application.service;

import com.minibank.account.application.dto.CreateAccountRequest;
import com.minibank.account.application.dto.AccountResponse;
import com.minibank.account.domain.aggregate.Account;
import com.minibank.account.domain.event.DomainEvent;
import com.minibank.account.domain.repository.AccountRepository;
import com.minibank.account.domain.valueobject.Money;
import com.minibank.account.infrastructure.kafka.KafkaEventPublisher;
import com.minibank.account.infrastructure.persistence.ProcessedEvent;
import com.minibank.account.infrastructure.persistence.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountService {
    
    private final AccountRepository accountRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final KafkaEventPublisher eventPublisher;
    
    @Transactional
    public AccountResponse createAccount(CreateAccountRequest request) {
        log.info("Creando cuenta para: {}", request.getOwnerEmail());
        
        Money initialBalance = Money.of(request.getInitialBalance(), request.getCurrency());
        
        Account account = Account.create(
            request.getOwnerName(),
            request.getOwnerEmail(),
            initialBalance
        );
        
        Account savedAccount = accountRepository.save(account);
        
        // Publicar eventos de dominio
        publishDomainEvents(savedAccount);
        
        log.info("Cuenta creada exitosamente: {}", savedAccount.getAccountNumber().getValue());
        
        return AccountResponse.fromDomain(savedAccount);
    }
    
    @Transactional(readOnly = true)
    public AccountResponse getAccount(String accountNumber) {
        Account account = accountRepository.findByAccountNumber(accountNumber)
            .orElseThrow(() -> new IllegalArgumentException("Cuenta no encontrada: " + accountNumber));
        
        return AccountResponse.fromDomain(account);
    }
    
    /**
     * Debita dinero de una cuenta de forma idempotente
     */
    @Transactional
    public void debitAccount(String accountNumber, BigDecimal amount, String transactionId) {
        log.info("Debitando {} de cuenta {} (transactionId: {})", amount, accountNumber, transactionId);
        
        // Verificar idempotencia
        if (processedEventRepository.existsByEventId(transactionId)) {
            log.info("Transacción {} ya fue procesada, ignorando", transactionId);
            return;
        }
        
        Account account = accountRepository.findByAccountNumberWithLock(accountNumber)
            .orElseThrow(() -> new IllegalArgumentException("Cuenta no encontrada: " + accountNumber));
        
        Money debitAmount = Money.of(amount, account.getBalance().getCurrency());
        account.debit(debitAmount, transactionId);
        
        accountRepository.save(account);
        
        // Marcar como procesado
        processedEventRepository.save(new ProcessedEvent(transactionId, "DEBIT"));
        
        // Publicar eventos
        publishDomainEvents(account);
        
        log.info("Débito exitoso. Nuevo balance: {}", account.getBalance());
    }
    
    /**
     * Acredita dinero a una cuenta de forma idempotente
     */
    @Transactional
    public void creditAccount(String accountNumber, BigDecimal amount, String transactionId) {
        log.info("Acreditando {} a cuenta {} (transactionId: {})", amount, accountNumber, transactionId);
        
        // Verificar idempotencia
        if (processedEventRepository.existsByEventId(transactionId)) {
            log.info("Transacción {} ya fue procesada, ignorando", transactionId);
            return;
        }
        
        Account account = accountRepository.findByAccountNumberWithLock(accountNumber)
            .orElseThrow(() -> new IllegalArgumentException("Cuenta no encontrada: " + accountNumber));
        
        Money creditAmount = Money.of(amount, account.getBalance().getCurrency());
        account.credit(creditAmount, transactionId);
        
        accountRepository.save(account);
        
        // Marcar como procesado
        processedEventRepository.save(new ProcessedEvent(transactionId, "CREDIT"));
        
        // Publicar eventos
        publishDomainEvents(account);
        
        log.info("Crédito exitoso. Nuevo balance: {}", account.getBalance());
    }
    
    private void publishDomainEvents(Account account) {
        for (DomainEvent event : account.getDomainEvents()) {
            eventPublisher.publish(event);
        }
        account.clearDomainEvents();
    }
}
```

## KafkaEventPublisher (Publicador de Eventos)

Crear: `account-service/src/main/java/com/minibank/account/infrastructure/kafka/KafkaEventPublisher.java`

```java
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
```

## AccountController (REST API)

Crear: `account-service/src/main/java/com/minibank/account/infrastructure/web/AccountController.java`

```java
package com.minibank.account.infrastructure.web;

import com.minibank.account.application.dto.CreateAccountRequest;
import com.minibank.account.application.dto.AccountResponse;
import com.minibank.account.application.service.AccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/accounts")
@RequiredArgsConstructor
public class AccountController {
    
    private final AccountService accountService;
    
    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(@Valid @RequestBody CreateAccountRequest request) {
        AccountResponse response = accountService.createAccount(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
    
    @GetMapping("/{accountNumber}")
    public ResponseEntity<AccountResponse> getAccount(@PathVariable String accountNumber) {
        AccountResponse response = accountService.getAccount(accountNumber);
        return ResponseEntity.ok(response);
    }
}
```

## Clase Principal

Crear: `account-service/src/main/java/com/minibank/account/AccountServiceApplication.java`

```java
package com.minibank.account;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class AccountServiceApplication {
    
    public static void main(String[] args) {
        SpringApplication.run(AccountServiceApplication.class, args);
    }
}
```

## Global Exception Handler

Crear: `account-service/src/main/java/com/minibank/account/infrastructure/web/GlobalExceptionHandler.java`

```java
package com.minibank.account.infrastructure.web;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException ex) {
        log.error("Error de validación: {}", ex.getMessage());
        return buildErrorResponse(ex.getMessage(), HttpStatus.BAD_REQUEST);
    }
    
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalState(IllegalStateException ex) {
        log.error("Error de estado: {}", ex.getMessage());
        return buildErrorResponse(ex.getMessage(), HttpStatus.CONFLICT);
    }
    
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(error ->
            errors.put(error.getField(), error.getDefaultMessage())
        );
        
        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now());
        response.put("status", HttpStatus.BAD_REQUEST.value());
        response.put("errors", errors);
        
        return ResponseEntity.badRequest().body(response);
    }
    
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneral(Exception ex) {
        log.error("Error inesperado", ex);
        return buildErrorResponse("Error interno del servidor", HttpStatus.INTERNAL_SERVER_ERROR);
    }
    
    private ResponseEntity<Map<String, Object>> buildErrorResponse(String message, HttpStatus status) {
        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now());
        response.put("status", status.value());
        response.put("error", status.getReasonPhrase());
        response.put("message", message);
        return ResponseEntity.status(status).body(response);
    }
}
```

## Configuración de Kafka

Crear: `account-service/src/main/java/com/minibank/account/infrastructure/config/KafkaConfig.java`

```java
package com.minibank.account.infrastructure.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {
    
    @Bean
    public NewTopic accountEventsTopic() {
        return TopicBuilder.name("account-events")
            .partitions(3)
            .replicas(1)
            .build();
    }
    
    @Bean
    public NewTopic transactionEventsTopic() {
        return TopicBuilder.name("transaction-events")
            .partitions(3)
            .replicas(1)
            .build();
    }
    
    @Bean
    public NewTopic transactionEventsDlq() {
        return TopicBuilder.name("transaction-events-dlq")
            .partitions(1)
            .replicas(1)
            .build();
    }
}
```

---

# SIGUIENTE PASO: Transaction Service

Ahora debes crear el Transaction Service siguiendo la misma estructura. Los archivos clave son:

## 1. Transaction Aggregate (DDD)

```java
@Entity
public class Transaction {
    @Id
    private String transactionId; // UUID
    
    private String fromAccountNumber;
    private String toAccountNumber;
    
    @Embedded
    private Money amount;
    
    @Enumerated(EnumType.STRING)
    private TransactionStatus status; // INITIATED, DEBITED, COMPLETED, FAILED, COMPENSATED
    
    private String idempotencyKey; // Para idempotencia
    
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    
    // Métodos de negocio
    public void markAsDebited() { ... }
    public void markAsCompleted() { ... }
    public void markAsFailed() { ... }
}
```

## 2. SAGA Implementation

El Transaction Service debe:

1. **Iniciar la SAGA:**
   - Crear Transaction en estado INITIATED
   - Publicar evento `DebitAccountCommand` a Kafka

2. **Escuchar eventos:**
   - `BalanceDebitedEvent` → Publicar `CreditAccountCommand`
   - `BalanceCreditedEvent` → Marcar Transaction como COMPLETED
   - `DebitFailedEvent` → Marcar Transaction como FAILED
   - `CreditFailedEvent` → Publicar `CompensateDebitCommand` (rollback)

## 3. Kafka Listener con DLQ

```java
@KafkaListener(
    topics = "account-events",
    groupId = "transaction-service-group",
    containerFactory = "kafkaListenerContainerFactory"
)
public void handleAccountEvent(BalanceDebitedEvent event) {
    try {
        // Procesar evento
        transactionService.handleAccountDebited(event);
    } catch (Exception e) {
        log.error("Error procesando evento", e);
        throw e; // Se reintentará automáticamente
    }
}
```

Configurar DLQ en `application.yml`:

```yaml
spring:
  kafka:
    consumer:
      properties:
        max.poll.interval.ms: 300000
    listener:
      ack-mode: manual
      missing-topics-fatal: false
    consumer:
      enable-auto-commit: false
```

---

# Tests Importantes

## Test de Idempotencia

```java
@Test
public void testDebitIdempotency() {
    String transactionId = UUID.randomUUID().toString();
    
    // Primera llamada
    accountService.debitAccount("ACC001", BigDecimal.valueOf(100), transactionId);
    Account account1 = accountRepository.findByAccountNumber("ACC001").get();
    
    // Segunda llamada con mismo transactionId
    accountService.debitAccount("ACC001", BigDecimal.valueOf(100), transactionId);
    Account account2 = accountRepository.findByAccountNumber("ACC001").get();
    
    // El balance debe ser igual - solo se procesó una vez
    assertEquals(account1.getBalance(), account2.getBalance());
}
```

## Test de Circuit Breaker

```java
@Test
public void testCircuitBreaker() {
    // Simular 10 fallos consecutivos
    for (int i = 0; i < 10; i++) {
        try {
            externalService.call();
        } catch (Exception e) {
            // Ignorar
        }
    }
    
    // Verificar que circuit breaker está abierto
    CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("externalService");
    assertEquals(CircuitBreaker.State.OPEN, cb.getState());
}
```

---

# Comandos para Ejecutar

```bash
# 1. Levantar infraestructura
docker-compose up -d

# 2. Verificar que todo está corriendo
docker-compose ps

# 3. Ver logs de Kafka
docker-compose logs -f kafka

# 4. Compilar y ejecutar Account Service
cd account-service
mvn clean install
mvn spring-boot:run

# 5. Probar creación de cuenta
curl -X POST http://localhost:8081/api/accounts \
  -H "Content-Type: application/json" \
  -d '{
    "ownerName": "Juan Pérez",
    "ownerEmail": "juan@example.com",
    "initialBalance": 10000.00,
    "currency": "COP"
  }'

# 6. Ver eventos en Kafdrop
# Abrir http://localhost:9000
# Ver topic: account-events
```

---

# Próximos Pasos

1. ✅ Account Service (COMPLETADO)
2. ⏳ Transaction Service (SIGUIENTE)
3. ⏳ Notification Service
4. ⏳ Audit Service (MongoDB)
5. ⏳ Circuit Breaker integration
6. ⏳ Tests de integración
7. ⏳ Dashboards de monitoreo

¿Quieres que continúe con el Transaction Service completo?
