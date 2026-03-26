# MiniBank - Cheat Sheet

## 🚀 Comandos Rápidos

### Docker
```bash
# Iniciar todo
docker-compose up -d

# Ver logs
docker-compose logs -f [servicio]

# Detener todo
docker-compose down

# Reiniciar servicio
docker-compose restart [servicio]

# Limpiar todo (⚠️ borra datos)
docker-compose down -v
```

### Maven
```bash
# Compilar
mvn clean install

# Ejecutar
mvn spring-boot:run

# Ejecutar tests
mvn test

# Saltar tests
mvn clean install -DskipTests
```

### Curl - API Testing
```bash
# Crear cuenta
curl -X POST http://localhost:8081/api/accounts \
  -H "Content-Type: application/json" \
  -d '{
    "ownerName": "Juan Pérez",
    "ownerEmail": "juan@example.com",
    "initialBalance": 100000.00,
    "currency": "COP"
  }'

# Consultar cuenta
curl http://localhost:8081/api/accounts/ACCXXXXXXXXXXXX

# Transferencia
curl -X POST http://localhost:8082/api/transactions/transfer \
  -H "Content-Type: application/json" \
  -d '{
    "fromAccountId": "ACCXXXXXXXXXXXX",
    "toAccountId": "ACCYYYYYYYYYYYY",
    "amount": 50000.00,
    "idempotencyKey": "unique-key-123"
  }'
```

### PostgreSQL
```bash
# Conectar
docker exec -it minibank-postgres-accounts psql -U minibank -d accounts_db

# Comandos útiles
\dt              # Listar tablas
\d accounts      # Describir tabla
SELECT * FROM accounts;
SELECT * FROM processed_events;
\q               # Salir
```

### MongoDB
```bash
# Conectar
docker exec -it minibank-mongodb mongosh -u minibank -p minibank123

# Comandos útiles
show dbs
use audit_db
show collections
db.audit_logs.find()
db.audit_logs.find({transactionId: "xxx"})
exit
```

### Kafka
```bash
# Ver topics
docker exec -it minibank-kafka kafka-topics --bootstrap-server localhost:9092 --list

# Consumir topic
docker exec -it minibank-kafka kafka-console-consumer \
  --bootstrap-server localhost:9092 \
  --topic account-events \
  --from-beginning

# Producir mensaje
docker exec -it minibank-kafka kafka-console-producer \
  --bootstrap-server localhost:9092 \
  --topic test-topic
```

---

## 📊 URLs Importantes

| Servicio | URL | Descripción |
|----------|-----|-------------|
| Account Service | http://localhost:8081 | API de cuentas |
| Transaction Service | http://localhost:8082 | API de transacciones |
| Notification Service | http://localhost:8083 | API de notificaciones |
| Audit Service | http://localhost:8084 | API de auditoría |
| Kafdrop (Kafka UI) | http://localhost:9000 | Interfaz de Kafka |
| Prometheus | http://localhost:9090 | Métricas |
| Grafana | http://localhost:3000 | Dashboards (admin/admin) |
| pgAdmin | http://localhost:5050 | UI PostgreSQL (admin@admin.com/admin) |

---

## 🔑 Conceptos Clave

### DDD - Aggregate Root
```java
// ✅ CORRECTO - Todo pasa por el Aggregate
account.debit(Money.cop(100), "tx-123");

// ❌ INCORRECTO - No modificar directamente
account.getBalance().setAmount(100);
```

### Value Object - Inmutabilidad
```java
// ✅ CORRECTO - Crear nuevo objeto
Money newBalance = balance.add(Money.cop(50));

// ❌ INCORRECTO - Value Objects son inmutables
balance.setAmount(balance.getAmount().add(50));
```

### Idempotencia
```java
@Transactional
public void processPayment(String paymentId) {
    // 1. Verificar si ya fue procesado
    if (processedEventRepository.existsByEventId(paymentId)) {
        return; // Ya procesado, no hacer nada
    }
    
    // 2. Procesar
    doPayment();
    
    // 3. Marcar como procesado (MISMA transacción)
    processedEventRepository.save(new ProcessedEvent(paymentId));
}
```

### SAGA - Estados
```
INITIATED → DEBITED → COMPLETED ✅
    ↓           ↓
  FAILED ←← COMPENSATED
```

### Circuit Breaker - Estados
```
CLOSED (normal) → OPEN (bloqueado) → HALF_OPEN (probando) → CLOSED
                                            ↓
                                          OPEN (falla)
```

---

## 📝 Patrones de Código

### 1. Repository Pattern
```java
public interface AccountRepository extends JpaRepository<Account, Long> {
    Optional<Account> findByAccountNumber(String accountNumber);
}
```

### 2. Factory Method (DDD)
```java
public class Account {
    private Account() {} // Constructor privado
    
    public static Account create(String owner, Money balance) {
        Account account = new Account();
        account.accountNumber = AccountNumber.generate();
        account.balance = balance;
        account.validate(); // Invariantes
        return account;
    }
}
```

### 3. Event Publishing
```java
@Transactional
public void createAccount(CreateAccountRequest request) {
    Account account = Account.create(...);
    accountRepository.save(account);
    
    // Publicar eventos de dominio
    for (DomainEvent event : account.getDomainEvents()) {
        eventPublisher.publish(event);
    }
    account.clearDomainEvents();
}
```

### 4. Kafka Listener
```java
@KafkaListener(topics = "account-events", groupId = "my-group")
public void handleEvent(ConsumerRecord<String, String> record) {
    String eventType = record.key();
    String payload = record.value();
    
    if ("BalanceDebited".equals(eventType)) {
        // Procesar evento
    }
}
```

### 5. Circuit Breaker
```java
@Service
public class MyService {
    @CircuitBreaker(name = "backendService", fallbackMethod = "fallback")
    public String callExternalService() {
        return restTemplate.getForObject("http://api.com/data", String.class);
    }
    
    public String fallback(Exception e) {
        return "Servicio no disponible, usando cache";
    }
}
```

### 6. Retry
```java
@Retry(name = "myRetry", fallbackMethod = "fallback")
public String unstableOperation() {
    // Operación que puede fallar
}
```

---

## 🧪 Tests Esenciales

### Test Unitario - DDD
```java
@Test
public void testDebitValidatesBalance() {
    Account account = Account.create("Juan", Money.cop(100));
    
    assertThrows(IllegalArgumentException.class, () -> {
        account.debit(Money.cop(200), "tx-1"); // Saldo insuficiente
    });
}
```

### Test de Integración - Idempotencia
```java
@Test
@Transactional
public void testIdempotency() {
    String txId = "idempotency-test-123";
    
    accountService.debitAccount("ACC001", BigDecimal.valueOf(100), txId);
    accountService.debitAccount("ACC001", BigDecimal.valueOf(100), txId);
    accountService.debitAccount("ACC001", BigDecimal.valueOf(100), txId);
    
    Account account = accountRepository.findByAccountNumber("ACC001").get();
    
    // Solo se debitó una vez
    assertEquals(BigDecimal.valueOf(9900), account.getBalance().getAmount());
}
```

### Test de Kafka
```java
@Test
public void testEventPublishing() {
    Account account = Account.create("Juan", Money.cop(100));
    accountRepository.save(account);
    
    // Verificar que se publicó evento
    ArgumentCaptor<DomainEvent> eventCaptor = ArgumentCaptor.forClass(DomainEvent.class);
    verify(eventPublisher).publish(eventCaptor.capture());
    
    DomainEvent event = eventCaptor.getValue();
    assertEquals("AccountCreated", event.eventType());
}
```

---

## 🔍 Debugging

### Ver Estado de Circuit Breaker
```java
@Autowired
private CircuitBreakerRegistry circuitBreakerRegistry;

public void checkCircuitBreaker() {
    CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("myService");
    
    System.out.println("Estado: " + cb.getState());
    System.out.println("Métricas: " + cb.getMetrics());
    
    // Estados: CLOSED, OPEN, HALF_OPEN, DISABLED, FORCED_OPEN
}
```

### Ver Offset de Kafka Consumer
```bash
docker exec -it minibank-kafka kafka-consumer-groups \
  --bootstrap-server localhost:9092 \
  --group my-group \
  --describe
```

### Logs Estructurados
```java
@Slf4j
public class MyService {
    public void process(String id) {
        log.info("Procesando transacción. txId={}, timestamp={}", 
            id, 
            LocalDateTime.now());
    }
}
```

---

## ⚡ Performance Tips

### 1. Índices en PostgreSQL
```sql
-- Buscar por campo específico frecuentemente
CREATE INDEX idx_accounts_email ON accounts(owner_email);

-- Índice compuesto para queries con múltiples condiciones
CREATE INDEX idx_transactions_account_date ON transactions(account_id, created_at);

-- Índice parcial para queries específicas
CREATE INDEX idx_active_accounts ON accounts(status) WHERE status = 'ACTIVE';
```

### 2. Batch Processing
```java
@Transactional
public void processMultiple(List<Transaction> transactions) {
    // Hibernate batchea automáticamente con:
    // spring.jpa.properties.hibernate.jdbc.batch_size=20
    transactionRepository.saveAll(transactions);
}
```

### 3. Kafka Batch Consumption
```yaml
spring:
  kafka:
    consumer:
      max-poll-records: 100  # Procesar hasta 100 mensajes a la vez
```

### 4. Connection Pooling
```yaml
spring:
  datasource:
    hikari:
      maximum-pool-size: 10
      minimum-idle: 5
      connection-timeout: 30000
```

---

## 🔒 Seguridad Básica

### 1. Validación de Input
```java
@PostMapping
public Response create(@Valid @RequestBody CreateRequest request) {
    // @Valid activa validaciones de Bean Validation
}

public class CreateRequest {
    @NotBlank
    @Email
    private String email;
    
    @Positive
    private BigDecimal amount;
}
```

### 2. Evitar SQL Injection
```java
// ✅ CORRECTO - Usa parámetros
@Query("SELECT a FROM Account a WHERE a.email = :email")
Optional<Account> findByEmail(@Param("email") String email);

// ❌ PELIGROSO - Concatenación de strings
@Query("SELECT a FROM Account a WHERE a.email = '" + email + "'")
```

---

## 📈 Métricas Importantes

### Prometheus Queries
```promql
# Rate de transacciones por segundo
rate(transactions_total[1m])

# Tasa de error
rate(transactions_total{status="failed"}[5m]) / rate(transactions_total[5m])

# Percentil 95 de latencia
histogram_quantile(0.95, rate(http_request_duration_seconds_bucket[5m]))

# Estado de Circuit Breaker
resilience4j_circuitbreaker_state{name="myService"}
```

---

## 🎯 Checklist Pre-Producción

- [ ] Todos los endpoints tienen validación
- [ ] Operaciones críticas son idempotentes
- [ ] Circuit breakers configurados
- [ ] Retry con backoff exponencial
- [ ] DLQ configurado y monitoreado
- [ ] Índices en columnas frecuentemente consultadas
- [ ] Logs estructurados con correlation IDs
- [ ] Métricas expuestas en /actuator/prometheus
- [ ] Health checks en /actuator/health
- [ ] Secrets en variables de entorno (no en código)
- [ ] Tests de integración para flujos críticos
- [ ] Documentación API actualizada

---

## 🆘 Contacto y Recursos

- Repositorio: [Tu repositorio]
- Documentación DDD: https://www.domainlanguage.com/ddd/
- Microservices Patterns: https://microservices.io/
- Resilience4j Docs: https://resilience4j.readme.io/
- Kafka Docs: https://kafka.apache.org/documentation/

¡Éxito! 🚀
