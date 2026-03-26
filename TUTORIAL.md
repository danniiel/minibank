# Tutorial Paso a Paso - MiniBank

## 🎯 Objetivo
Aprender los conceptos del feedback construyendo un sistema bancario desde cero.

---

## FASE 1: Setup Inicial (30 minutos)

### Paso 1.1: Clonar/Descargar el Proyecto

```bash
# Si descargaste el proyecto:
cd minibank

# Verificar estructura
ls -la
# Deberías ver: account-service/, docker-compose.yml, README.md, etc.
```

### Paso 1.2: Levantar Infraestructura

```bash
# Levantar PostgreSQL, MongoDB, Kafka, etc.
docker-compose up -d

# Verificar que todo esté corriendo
docker-compose ps

# Deberías ver:
# ✓ minibank-postgres-accounts
# ✓ minibank-postgres-transactions
# ✓ minibank-mongodb
# ✓ minibank-kafka
# ✓ minibank-zookeeper
# ✓ minibank-kafdrop
# ✓ minibank-prometheus
# ✓ minibank-grafana
```

### Paso 1.3: Verificar Conexiones

```bash
# Test PostgreSQL
docker exec -it minibank-postgres-accounts psql -U minibank -d accounts_db -c "SELECT version();"

# Test MongoDB
docker exec -it minibank-mongodb mongosh -u minibank -p minibank123 --eval "db.version()"

# Ver Kafka UI
open http://localhost:9000  # Kafdrop
```

---

## FASE 2: Compilar y Ejecutar Account Service (45 minutos)

### Paso 2.1: Entender la Estructura DDD

Abre el proyecto en tu IDE y explora:

```
account-service/
├── domain/                    # ← Lógica de negocio pura
│   ├── aggregate/
│   │   └── Account.java      # ← AGGREGATE ROOT (concepto clave de DDD)
│   ├── valueobject/
│   │   ├── Money.java        # ← VALUE OBJECT (inmutable, con lógica)
│   │   └── AccountNumber.java
│   ├── event/
│   │   ├── AccountCreatedEvent.java     # ← DOMAIN EVENTS
│   │   ├── BalanceDebitedEvent.java
│   │   └── BalanceCreditedEvent.java
│   └── repository/
│       └── AccountRepository.java
├── application/               # ← Casos de uso
│   ├── service/
│   │   └── AccountService.java
│   └── dto/
├── infrastructure/            # ← Detalles técnicos
│   ├── web/
│   │   └── AccountController.java
│   ├── kafka/
│   │   └── KafkaEventPublisher.java
│   └── persistence/
│       └── ProcessedEvent.java    # ← Para IDEMPOTENCIA
```

**🔍 Concepto Importante - AGGREGATE ROOT:**

El `Account` es un Aggregate Root, lo que significa:
1. Todas las modificaciones al balance pasan por métodos del Account
2. No se puede hacer `account.getBalance().setAmount(100)` directamente
3. Account mantiene sus invariantes (ej: balance nunca negativo)

**Lee el código de `Account.java` y observa:**
- Constructor privado - solo se crea con `Account.create()`
- Métodos `debit()` y `credit()` validan reglas de negocio
- Lanza eventos de dominio después de cada operación

### Paso 2.2: Compilar Account Service

```bash
cd account-service

# Compilar
mvn clean install

# Si ves errores, probablemente necesitas Java 17:
java -version  # Debe ser 17 o superior
```

### Paso 2.3: Configurar application.yml

Verifica que `src/main/resources/application.yml` tenga las URLs correctas:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/accounts_db
  kafka:
    bootstrap-servers: localhost:9092
```

### Paso 2.4: Ejecutar Account Service

```bash
# En una terminal dedicada:
mvn spring-boot:run

# Deberías ver logs como:
# Started AccountServiceApplication in X seconds
# Kafka producer created
```

### Paso 2.5: Probar Account Service

**Abrir nueva terminal** y ejecutar:

```bash
# Crear cuenta
curl -X POST http://localhost:8081/api/accounts \
  -H "Content-Type: application/json" \
  -d '{
    "ownerName": "Tu Nombre",
    "ownerEmail": "tu@email.com",
    "initialBalance": 100000.00,
    "currency": "COP"
  }'

# Deberías recibir algo como:
# {
#   "id": 1,
#   "accountNumber": "ACCXXXXXXXXXXXX",
#   "ownerName": "Tu Nombre",
#   "balance": 100000.00,
#   "status": "ACTIVE"
# }

# Guardar el accountNumber para después
ACCOUNT_NUMBER="ACCXXXXXXXXXXXX"

# Consultar cuenta
curl http://localhost:8081/api/accounts/$ACCOUNT_NUMBER
```

### Paso 2.6: Ver Eventos en Kafka

1. Abre Kafdrop: http://localhost:9000
2. Click en topic "account-events"
3. Verás el evento `AccountCreated`
4. **Observa la estructura del evento**

**📝 Ejercicio:**
Crea 2 cuentas más y observa los eventos en Kafka.

---

## FASE 3: Entender Idempotencia (30 minutos)

### Paso 3.1: Explorar ProcessedEvent

Abre `ProcessedEvent.java` y lee el concepto:

```java
// Esta tabla guarda los IDs de eventos ya procesados
@Table(uniqueConstraints = @UniqueConstraint(columnNames = "event_id"))
public class ProcessedEvent {
    private String eventId;        // ← ID único de la transacción
    private LocalDateTime processedAt;
}
```

### Paso 3.2: Ver Idempotencia en Acción

En `AccountService.java`, busca el método `debitAccount`:

```java
@Transactional
public void debitAccount(String accountNumber, BigDecimal amount, String transactionId) {
    // VERIFICACIÓN DE IDEMPOTENCIA
    if (processedEventRepository.existsByEventId(transactionId)) {
        log.info("Transacción {} ya fue procesada, ignorando", transactionId);
        return;  // ← No procesa de nuevo!
    }
    
    // Procesar...
    
    // MARCAR COMO PROCESADO (en la misma transacción!)
    processedEventRepository.save(new ProcessedEvent(transactionId, "DEBIT"));
}
```

**🔑 Concepto Clave:**
- Si el sistema recibe el mismo `transactionId` 100 veces
- Solo la primera vez hace el débito
- Las otras 99 veces detecta que ya fue procesado y retorna

**¿Por qué esto es crítico en fintech?**
- Reintento automático de red puede duplicar pagos
- Kafka puede entregar el mismo mensaje 2 veces
- Circuit breaker puede causar reintentos

### Paso 3.3: Verificar en Base de Datos

```bash
# Conectarse a PostgreSQL
docker exec -it minibank-postgres-accounts psql -U minibank -d accounts_db

# Ver eventos procesados
SELECT * FROM processed_events;

# Salir
\q
```

---

## FASE 4: Implementar Transaction Service (2-3 horas)

Ahora vamos a crear el Transaction Service que implementa el patrón SAGA.

### Paso 4.1: Crear Estructura Base

```bash
cd ..  # Volver a raíz de minibank
mkdir -p transaction-service/src/main/java/com/minibank/transaction/{domain,application,infrastructure}
mkdir -p transaction-service/src/main/resources
```

### Paso 4.2: Copiar pom.xml desde Account Service

```bash
cp account-service/pom.xml transaction-service/pom.xml

# Editar y cambiar:
# <artifactId>transaction-service</artifactId>
# <name>Transaction Service</name>
```

### Paso 4.3: Crear application.yml

```yaml
spring:
  application:
    name: transaction-service
  datasource:
    url: jdbc:postgresql://localhost:5433/transactions_db  # ← Puerto 5433!
    username: minibank
    password: minibank123
  kafka:
    bootstrap-servers: localhost:9092

server:
  port: 8082  # ← Puerto diferente!
```

### Paso 4.4: Crear Transaction Aggregate

Crea `transaction-service/src/main/java/com/minibank/transaction/domain/aggregate/Transaction.java`:

```java
@Entity
@Table(name = "transactions")
public class Transaction {
    
    @Id
    private String transactionId;  // UUID
    
    private String fromAccountNumber;
    private String toAccountNumber;
    
    @Embedded
    private Money amount;
    
    @Enumerated(EnumType.STRING)
    private TransactionStatus status;
    
    @Column(unique = true)
    private String idempotencyKey;
    
    // Estados de la SAGA
    public void markAsDebited() {
        validateTransition(TransactionStatus.INITIATED, TransactionStatus.DEBITED);
        this.status = TransactionStatus.DEBITED;
    }
    
    public void markAsCompleted() {
        validateTransition(TransactionStatus.DEBITED, TransactionStatus.COMPLETED);
        this.status = TransactionStatus.COMPLETED;
    }
    
    public void markAsFailed(String reason) {
        this.status = TransactionStatus.FAILED;
        this.failureReason = reason;
    }
    
    private void validateTransition(TransactionStatus from, TransactionStatus to) {
        if (this.status != from) {
            throw new IllegalStateException(
                String.format("No se puede transicionar de %s a %s (estado actual: %s)",
                    from, to, this.status)
            );
        }
    }
}
```

### Paso 4.5: Crear TransactionStatus Enum

```java
public enum TransactionStatus {
    INITIATED,      // 1. Transferencia iniciada
    DEBITED,        // 2. Dinero debitado de cuenta origen
    COMPLETED,      // 3. Dinero acreditado en cuenta destino (ÉXITO)
    FAILED,         // X. Falló en algún paso
    COMPENSATED     // Rollback realizado
}
```

### Paso 4.6: Implementar SAGA - Parte 1 (Iniciar)

Crea `TransactionService.java`:

```java
@Service
@RequiredArgsConstructor
@Slf4j
public class TransactionService {
    
    private final TransactionRepository transactionRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    
    @Transactional
    public TransactionResponse initiateTransfer(TransferRequest request) {
        log.info("Iniciando transferencia: {} → {} ({})", 
            request.getFromAccountId(), 
            request.getToAccountId(), 
            request.getAmount());
        
        // Verificar idempotencia
        if (transactionRepository.existsByIdempotencyKey(request.getIdempotencyKey())) {
            log.info("Transferencia ya existe: {}", request.getIdempotencyKey());
            Transaction existing = transactionRepository
                .findByIdempotencyKey(request.getIdempotencyKey())
                .orElseThrow();
            return TransactionResponse.fromDomain(existing);
        }
        
        // Crear transacción en estado INITIATED
        Transaction transaction = Transaction.create(
            request.getFromAccountId(),
            request.getToAccountId(),
            Money.cop(request.getAmount()),
            request.getIdempotencyKey()
        );
        
        transaction = transactionRepository.save(transaction);
        
        // PASO 1 DE LA SAGA: Publicar comando para debitar
        DebitAccountCommand command = new DebitAccountCommand(
            transaction.getTransactionId(),
            request.getFromAccountId(),
            request.getAmount()
        );
        
        kafkaTemplate.send("transaction-commands", "DEBIT_ACCOUNT", command);
        
        log.info("Comando de débito publicado. TransactionId: {}", 
            transaction.getTransactionId());
        
        return TransactionResponse.fromDomain(transaction);
    }
}
```

### Paso 4.7: Implementar SAGA - Parte 2 (Escuchar Eventos)

Crea `TransactionEventListener.java`:

```java
@Component
@RequiredArgsConstructor
@Slf4j
public class TransactionEventListener {
    
    private final TransactionService transactionService;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    
    /**
     * PASO 2 DE LA SAGA: Cuenta origen fue debitada exitosamente
     */
    @KafkaListener(topics = "account-events", groupId = "transaction-service-group")
    public void handleAccountEvent(ConsumerRecord<String, String> record) {
        String eventType = record.key();
        
        if ("BalanceDebited".equals(eventType)) {
            BalanceDebitedEvent event = parseEvent(record.value(), BalanceDebitedEvent.class);
            log.info("Evento recibido: Cuenta {} debitada. TransactionId: {}", 
                event.getAccountNumber(), 
                event.getTransactionId());
            
            // Actualizar transacción a DEBITED
            Transaction transaction = transactionRepository
                .findById(event.getTransactionId())
                .orElseThrow();
            
            transaction.markAsDebited();
            transactionRepository.save(transaction);
            
            // SIGUIENTE PASO: Acreditar a cuenta destino
            CreditAccountCommand command = new CreditAccountCommand(
                transaction.getTransactionId(),
                transaction.getToAccountNumber(),
                transaction.getAmount().getAmount()
            );
            
            kafkaTemplate.send("transaction-commands", "CREDIT_ACCOUNT", command);
            log.info("Comando de crédito publicado para transacción: {}", 
                transaction.getTransactionId());
        }
        
        if ("BalanceCredited".equals(eventType)) {
            BalanceCreditedEvent event = parseEvent(record.value(), BalanceCreditedEvent.class);
            log.info("Evento recibido: Cuenta {} acreditada. TransactionId: {}", 
                event.getAccountNumber(), 
                event.getTransactionId());
            
            // COMPLETAR SAGA
            Transaction transaction = transactionRepository
                .findById(event.getTransactionId())
                .orElseThrow();
            
            transaction.markAsCompleted();
            transactionRepository.save(transaction);
            
            log.info("✅ SAGA COMPLETADA - Transacción: {}", 
                transaction.getTransactionId());
        }
    }
    
    /**
     * COMPENSACIÓN: Si falla el crédito, hacer rollback del débito
     */
    @KafkaListener(topics = "account-events", groupId = "transaction-service-compensation")
    public void handleFailures(ConsumerRecord<String, String> record) {
        String eventType = record.key();
        
        if ("CreditFailed".equals(eventType)) {
            // Publicar comando de compensación
            // (devolver el dinero a la cuenta origen)
        }
    }
}
```

**🎯 Flujo Completo de la SAGA:**

```
Usuario → POST /transfer
    ↓
TransactionService crea Transaction(INITIATED)
    ↓
Publica: DebitAccountCommand
    ↓
AccountService recibe comando → Debita cuenta
    ↓
Publica: BalanceDebitedEvent
    ↓
TransactionService recibe evento → Transaction(DEBITED)
    ↓
Publica: CreditAccountCommand
    ↓
AccountService recibe comando → Acredita cuenta
    ↓
Publica: BalanceCreditedEvent
    ↓
TransactionService recibe evento → Transaction(COMPLETED) ✅
```

---

## FASE 5: Circuit Breaker (45 minutos)

### Paso 5.1: Agregar Dependencia

Ya está en el pom.xml:
```xml
<dependency>
    <groupId>io.github.resilience4j</groupId>
    <artifactId>resilience4j-spring-boot3</artifactId>
</dependency>
```

### Paso 5.2: Configurar Circuit Breaker

En `application.yml`:

```yaml
resilience4j:
  circuitbreaker:
    instances:
      accountService:
        slidingWindowSize: 10          # Ventana de 10 llamadas
        failureRateThreshold: 50       # Abre si 50% fallan
        waitDurationInOpenState: 30s   # Espera 30s antes de probar
        permittedNumberOfCallsInHalfOpenState: 3
```

### Paso 5.3: Usar Circuit Breaker

```java
@Service
@RequiredArgsConstructor
public class AccountServiceClient {
    
    private final RestTemplate restTemplate;
    private final CircuitBreaker circuitBreaker;
    
    public AccountResponse getAccount(String accountNumber) {
        return circuitBreaker.executeSupplier(() -> {
            return restTemplate.getForObject(
                "http://localhost:8081/api/accounts/" + accountNumber,
                AccountResponse.class
            );
        });
    }
    
    public AccountResponse getAccountWithFallback(String accountNumber) {
        Try<AccountResponse> result = circuitBreaker.executeTrySupplier(() ->
            restTemplate.getForObject(
                "http://localhost:8081/api/accounts/" + accountNumber,
                AccountResponse.class
            )
        );
        
        return result.recover(throwable -> {
            log.warn("Circuit breaker abierto, usando fallback");
            return AccountResponse.cached(accountNumber);  // Cache o valor por defecto
        }).get();
    }
}
```

### Paso 5.4: Probar Circuit Breaker

```bash
# Terminal 1: Ejecutar Transaction Service
cd transaction-service
mvn spring-boot:run

# Terminal 2: Detener Account Service
# (Ctrl+C en su terminal)

# Terminal 3: Intentar transferencias
for i in {1..15}; do
  echo "Intento $i"
  curl -X POST http://localhost:8082/api/transactions/transfer \
    -H "Content-Type: application/json" \
    -d '{...}'
  sleep 1
done

# Ver logs: después de ~5 fallos, el circuit breaker se abre
# y los siguientes intentos fallan inmediatamente
```

---

## FASE 6: Dead Letter Queue (30 minutos)

### Paso 6.1: Configurar DLQ en Account Service

En `application.yml`:

```yaml
spring:
  kafka:
    listener:
      ack-mode: manual
    consumer:
      enable-auto-commit: false
      max-poll-records: 10
      properties:
        # Reintentar 3 veces antes de enviar a DLQ
        max.poll.interval.ms: 300000
```

### Paso 6.2: Crear Listener para DLQ

```java
@Component
@Slf4j
public class DeadLetterQueueListener {
    
    @KafkaListener(topics = "transaction-commands-dlq")
    public void handleDLQ(ConsumerRecord<String, String> record) {
        log.error("⚠️ Mensaje en DLQ - requiere intervención manual");
        log.error("Topic: {}, Key: {}, Value: {}", 
            record.topic(), 
            record.key(), 
            record.value());
        
        // Aquí puedes:
        // 1. Enviar alerta al equipo
        // 2. Guardar en base de datos para análisis
        // 3. Intentar reprocesar manualmente
        
        alertService.notifyTeam("Mensaje en DLQ detectado");
    }
}
```

### Paso 6.3: Simular Mensaje que Va a DLQ

```java
@KafkaListener(topics = "transaction-commands")
public void processCommand(ConsumerRecord<String, String> record, 
                          Acknowledgment ack) {
    try {
        // Simular fallo aleatorio
        if (Math.random() < 0.3) {  // 30% de probabilidad de fallo
            throw new RuntimeException("Error simulado");
        }
        
        // Procesar normalmente
        processTransaction(record.value());
        ack.acknowledge();  // Confirmar procesamiento
        
    } catch (Exception e) {
        log.error("Error procesando mensaje, será reintentado", e);
        // NO hacer ack() - Kafka reintentará automáticamente
        throw e;
    }
}
```

---

## FASE 7: Bases de Datos - SQL vs NoSQL (30 minutos)

### Ejercicio: ¿Cuál Base de Datos Usar?

**Caso 1: Cuentas Bancarias**
- ✅ **PostgreSQL (SQL)**
- ¿Por qué? Necesitamos ACID para transferencias
- Transacciones deben ser atómicas
- No podemos perder consistencia

**Caso 2: Logs de Auditoría**
- ✅ **MongoDB (NoSQL)**
- ¿Por qué? Alto volumen de escrituras
- No necesitamos joins
- Esquema flexible (diferentes tipos de eventos)

### Paso 7.1: Crear Audit Service con MongoDB

```java
@Document(collection = "audit_logs")
@Data
public class AuditLog {
    @Id
    private String id;
    
    @Indexed
    private String transactionId;
    
    @Indexed
    private String eventType;
    
    private String accountNumber;
    private BigDecimal amount;
    private Map<String, Object> metadata;  // ← Esquema flexible!
    
    @Indexed
    private LocalDateTime timestamp;
}

@Repository
public interface AuditLogRepository extends MongoRepository<AuditLog, String> {
    // MongoDB permite queries flexibles
    List<AuditLog> findByAccountNumberAndTimestampBetween(
        String accountNumber, 
        LocalDateTime start, 
        LocalDateTime end
    );
}
```

### Paso 7.2: Optimización con EXPLAIN

```bash
# Conectar a PostgreSQL
docker exec -it minibank-postgres-accounts psql -U minibank -d accounts_db

# Query sin índice
EXPLAIN ANALYZE 
SELECT * FROM accounts WHERE owner_email = 'juan@example.com';

# Resultado:
# Seq Scan on accounts  (cost=0.00..35.50 rows=1 width=200) (actual time=0.234..0.456 rows=1 loops=1)

# Crear índice
CREATE INDEX idx_accounts_owner_email ON accounts(owner_email);

# Misma query con índice
EXPLAIN ANALYZE 
SELECT * FROM accounts WHERE owner_email = 'juan@example.com';

# Resultado:
# Index Scan using idx_accounts_owner_email  (cost=0.15..8.17 rows=1 width=200) (actual time=0.032..0.034 rows=1 loops=1)
# ← ¡13x más rápido!
```

**📝 Ejercicio:**
1. Inserta 10,000 cuentas con un script
2. Mide tiempo de búsqueda sin índice
3. Agrega índice
4. Mide de nuevo
5. Compara resultados

---

## FASE 8: Monitoreo y Observabilidad (30 minutos)

### Paso 8.1: Ver Métricas en Prometheus

1. Abrir http://localhost:9090
2. Query: `transactions_total`
3. Ver rate: `rate(transactions_total[1m])`

### Paso 8.2: Crear Dashboard en Grafana

1. Abrir http://localhost:3000 (admin/admin)
2. Add Data Source → Prometheus (http://prometheus:9090)
3. Create Dashboard
4. Add Panel:
   - Query: `rate(transactions_total{status="success"}[1m])`
   - Title: "Transacciones Exitosas por Minuto"

### Paso 8.3: Métricas Personalizadas

```java
@Component
public class TransactionMetrics {
    private final Counter successCounter;
    private final Counter failureCounter;
    private final Timer transactionTimer;
    
    public TransactionMetrics(MeterRegistry registry) {
        this.successCounter = Counter.builder("transactions.success")
            .description("Transacciones exitosas")
            .register(registry);
            
        this.failureCounter = Counter.builder("transactions.failed")
            .description("Transacciones fallidas")
            .register(registry);
            
        this.transactionTimer = Timer.builder("transactions.duration")
            .description("Duración de transacciones")
            .register(registry);
    }
    
    public void recordSuccess() {
        successCounter.increment();
    }
    
    public void recordFailure() {
        failureCounter.increment();
    }
    
    public <T> T timed(Supplier<T> operation) {
        return transactionTimer.record(operation);
    }
}
```

---

## ✅ Checklist de Aprendizaje Final

Después de completar este proyecto, deberías poder:

### Microservicios
- [ ] Explicar qué es un Bounded Context
- [ ] Identificar cuándo separar un servicio
- [ ] Implementar comunicación entre servicios con Kafka
- [ ] Evitar dependencias circulares

### DDD
- [ ] Identificar un Aggregate Root
- [ ] Crear Value Objects inmutables
- [ ] Mantener invariantes de negocio
- [ ] Publicar y consumir Domain Events

### Eventos y Asincronía
- [ ] Configurar Kafka producer y consumer
- [ ] Garantizar idempotencia en operaciones críticas
- [ ] Manejar Dead Letter Queues
- [ ] Implementar retry con backoff exponencial

### SAGA Pattern
- [ ] Explicar SAGA coreografiada vs orquestada
- [ ] Implementar transacciones distribuidas
- [ ] Manejar compensaciones (rollback)
- [ ] Mantener consistencia eventual

### Resiliencia
- [ ] Configurar Circuit Breaker
- [ ] Implementar fallbacks
- [ ] Probar recuperación ante fallos
- [ ] Monitorear estados del circuit breaker

### Bases de Datos
- [ ] Elegir entre SQL y NoSQL según el caso
- [ ] Usar EXPLAIN para optimizar queries
- [ ] Crear índices apropiados
- [ ] Entender trade-offs de consistencia

---

## 🎓 Ejercicios Adicionales

### Ejercicio 1: Límite Diario de Transferencias
Implementa un límite de $50,000,000 COP por día por cuenta.

**Pistas:**
- Agregar `@Entity DailyLimit` con `date` y `amountUsed`
- Validar en `Transaction.create()`
- Resetear cada día

### Ejercicio 2: Notificaciones por Email
Crea Notification Service que envíe emails cuando:
- Se crea una cuenta
- Se completa una transferencia
- Falla una transferencia

### Ejercicio 3: Concurrency
¿Qué pasa si dos transferencias intentan debitar la misma cuenta simultáneamente?
- Investiga Optimistic Locking vs Pessimistic Locking
- Prueba con JMeter o bombardeo de curl

### Ejercicio 4: Event Sourcing
Refactoriza Account Service para usar Event Sourcing completo:
- En vez de guardar balance actual, guarda todos los eventos
- Reconstruir estado sumando eventos

---

## 📚 Recursos para Profundizar

**Libros (recomendados en orden):**
1. "Domain-Driven Design Distilled" - Vaughn Vernon (corto, fácil)
2. "Building Microservices" - Sam Newman
3. "Enterprise Integration Patterns" - Gregor Hohpe

**Cursos Online:**
- "Microservices with Spring Boot" - Udemy
- "Event-Driven Architecture" - Pluralsight
- "Kafka for Beginners" - Confluent

**Artículos Clave:**
- https://martinfowler.com/bliki/CircuitBreaker.html
- https://microservices.io/patterns/data/saga.html
- https://docs.confluent.io/platform/current/streams/concepts.html

---

## 🐛 Troubleshooting Común

### Error: "Cannot connect to Kafka"
```bash
# Verificar que Kafka está corriendo
docker-compose logs kafka

# Reiniciar Kafka
docker-compose restart kafka
```

### Error: "Port 8081 already in use"
```bash
# Encontrar proceso
lsof -i :8081

# Matar proceso
kill -9 <PID>
```

### PostgreSQL no acepta conexiones
```bash
# Verificar logs
docker-compose logs postgres-accounts

# Recrear contenedor
docker-compose down
docker-compose up -d
```

---

¡Éxito con tu aprendizaje! 🚀
