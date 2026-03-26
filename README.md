# MiniBank - Proyecto Práctico Microservicios

## 🎯 Objetivo del Proyecto

Construir un sistema bancario simplificado que demuestre:
- ✅ Ecosistema de Microservicios con responsabilidades claras
- ✅ Arquitectura Orientada a Eventos (Kafka)
- ✅ Resiliencia (Circuit Breaker, Retry)
- ✅ Domain-Driven Design (DDD)
- ✅ Bases de Datos SQL y NoSQL
- ✅ Idempotencia en transacciones
- ✅ Dead Letter Queue (DLQ)

## 🏗️ Arquitectura

```
┌─────────────────┐         ┌──────────────────┐         ┌─────────────────┐
│ Account Service │◄────────┤  Transaction     │────────►│  Notification   │
│   (PostgreSQL)  │         │    Service       │         │    Service      │
│                 │         │  (PostgreSQL)    │         │                 │
└─────────────────┘         └──────────────────┘         └─────────────────┘
         │                           │                            │
         │                           │                            │
         └───────────────────────────┴────────────────────────────┘
                                     │
                              ┌──────▼───────┐
                              │    Kafka     │
                              │  (Events)    │
                              └──────┬───────┘
                                     │
                              ┌──────▼───────┐
                              │ Audit Service│
                              │  (MongoDB)   │
                              └──────────────┘
```

## 🚀 Fases del Proyecto

### Fase 1: Setup Inicial (Día 1)
- [ ] Configurar infraestructura con Docker Compose
- [ ] Crear Account Service básico
- [ ] Crear base de datos PostgreSQL

### Fase 2: DDD y Aggregate Roots (Día 2-3)
- [ ] Implementar Account como Aggregate Root
- [ ] Definir Value Objects (Money, AccountNumber)
- [ ] Implementar invariantes de negocio

### Fase 3: Transaction Service (Día 4-5)
- [ ] Implementar servicio de transacciones
- [ ] Patrón SAGA para transacciones distribuidas
- [ ] Idempotencia con tablas de eventos procesados

### Fase 4: Eventos y Kafka (Día 6-7)
- [ ] Configurar Kafka
- [ ] Publicar eventos de transacciones
- [ ] Consumir eventos en Notification Service

### Fase 5: Resiliencia (Día 8-9)
- [ ] Implementar Circuit Breaker con Resilience4j
- [ ] Configurar Retry con backoff exponencial
- [ ] Simular fallos y probar recuperación

### Fase 6: Dead Letter Queue (Día 10)
- [ ] Configurar DLQ en Kafka
- [ ] Manejar mensajes fallidos
- [ ] Dashboard de monitoreo

### Fase 7: Audit Service con MongoDB (Día 11-12)
- [ ] Servicio de auditoría con NoSQL
- [ ] Logs de todas las operaciones
- [ ] Queries de análisis

### Fase 8: Testing y Observabilidad (Día 13-14)
- [ ] Tests de integración
- [ ] Métricas con Prometheus
- [ ] Dashboards con Grafana

## 📋 Prerrequisitos

- Java 17+
- Maven 3.8+
- Docker y Docker Compose
- IDE (IntelliJ IDEA recomendado)
- Postman o curl para pruebas

## 🏃 Guía de Inicio Rápido

### 1. Levantar Infraestructura

```bash
cd minibank
docker-compose up -d
```

Esto levanta:
- PostgreSQL (puerto 5432, 5433)
- MongoDB (puerto 27017)
- Kafka + Zookeeper (puerto 9092)
- Kafdrop (UI para Kafka en http://localhost:9000)

### 2. Compilar Servicios

```bash
# Account Service
cd account-service
mvn clean install
mvn spring-boot:run

# Transaction Service
cd ../transaction-service
mvn clean install
mvn spring-boot:run

# Notification Service
cd ../notification-service
mvn clean install
mvn spring-boot:run

# Audit Service
cd ../audit-service
mvn clean install
mvn spring-boot:run
```

### 3. Probar el Sistema

```bash
# Crear cuenta
curl -X POST http://localhost:8081/api/accounts \
  -H "Content-Type: application/json" \
  -d '{
    "ownerName": "Juan Pérez",
    "initialBalance": 10000.00,
    "currency": "COP"
  }'

# Consultar cuenta
curl http://localhost:8081/api/accounts/{accountId}

# Realizar transferencia
curl -X POST http://localhost:8082/api/transactions/transfer \
  -H "Content-Type: application/json" \
  -d '{
    "fromAccountId": "ACC001",
    "toAccountId": "ACC002",
    "amount": 5000.00,
    "idempotencyKey": "unique-key-123"
  }'
```

## 📚 Conceptos Clave Implementados

### 1. Bounded Contexts (DDD)

**Account Context:**
- Aggregate: Account
- Value Objects: Money, AccountNumber
- Domain Events: AccountCreated, BalanceUpdated

**Transaction Context:**
- Aggregate: Transaction
- Value Objects: TransactionId, Money
- Domain Events: TransactionInitiated, TransactionCompleted, TransactionFailed

### 2. SAGA Pattern

Implementamos SAGA coreografiada para transferencias:

```
1. Transaction Service → TransactionInitiated
2. Account Service → DebitAccount
   └─ Success → AccountDebited
   └─ Failure → DebitFailed
3. Transaction Service escucha AccountDebited → CreditAccount
   └─ Success → TransactionCompleted
   └─ Failure → CompensateDebit (rollback)
```

### 3. Idempotencia

Todas las transacciones usan:
```java
@Table(uniqueConstraints = @UniqueConstraint(columnNames = "idempotency_key"))
public class ProcessedEvent {
    private String idempotencyKey;
    private LocalDateTime processedAt;
}
```

### 4. Circuit Breaker

Configurado en llamadas entre servicios:
```yaml
resilience4j.circuitbreaker:
  instances:
    accountService:
      failureRateThreshold: 50
      waitDurationInOpenState: 30s
      slidingWindowSize: 10
```

## 🧪 Escenarios de Prueba

### Escenario 1: Transferencia Exitosa
1. Crear dos cuentas con saldo
2. Realizar transferencia
3. Verificar saldos actualizados
4. Verificar evento en Kafka
5. Verificar notificación enviada
6. Verificar log en MongoDB

### Escenario 2: Transferencia con Saldo Insuficiente
1. Crear cuenta con saldo bajo
2. Intentar transferencia mayor al saldo
3. Verificar que falla apropiadamente
4. Verificar evento de fallo
5. Verificar que no hay cambios en saldos

### Escenario 3: Idempotencia
1. Enviar misma transferencia 3 veces (mismo idempotencyKey)
2. Verificar que solo se procesa una vez
3. Verificar que las otras dos retornan resultado sin duplicar

### Escenario 4: Circuit Breaker
1. Detener Account Service
2. Intentar varias transferencias
3. Verificar que Circuit Breaker se abre
4. Reiniciar Account Service
5. Verificar que Circuit Breaker se recupera

### Escenario 5: Dead Letter Queue
1. Enviar mensaje malformado a Kafka
2. Verificar reintentos automáticos
3. Verificar que llega a DLQ después de max intentos
4. Revisar DLQ y procesar manualmente

## 📊 Monitoreo

### Acceso a Herramientas

- **Kafdrop (Kafka UI):** http://localhost:9000
- **Prometheus:** http://localhost:9090
- **Grafana:** http://localhost:3000 (admin/admin)
- **pgAdmin:** http://localhost:5050 (admin@admin.com/admin)

### Métricas Importantes

```
# Tasa de transacciones
transactions_total{status="success"}
transactions_total{status="failed"}

# Circuit Breaker
resilience4j_circuitbreaker_state{name="accountService"}

# Eventos Kafka
kafka_consumer_lag
```

## 🎓 Ejercicios Adicionales

### Ejercicio 1: Agregar Límite Diario
Implementa un límite de transferencias diarias por cuenta usando DDD.

### Ejercicio 2: Scheduled Transactions
Agrega capacidad de programar transferencias futuras.

### Ejercicio 3: Multi-Currency
Soporta múltiples monedas con conversión usando un servicio externo.

### Ejercicio 4: Event Sourcing
Refactoriza Account Service para usar Event Sourcing completo.

### Ejercicio 5: CQRS
Separa modelos de lectura y escritura para queries complejas.

## 🐛 Troubleshooting

### Kafka no conecta
```bash
docker-compose logs kafka
# Verificar que Zookeeper esté corriendo
docker-compose ps
```

### PostgreSQL no inicia
```bash
# Limpiar volúmenes
docker-compose down -v
docker-compose up -d
```

### Circuit Breaker siempre abierto
```bash
# Verificar configuración en application.yml
# Revisar logs de Resilience4j
```

## 📖 Recursos Adicionales

- [Documentación Kafka](https://kafka.apache.org/documentation/)
- [Resilience4j Guide](https://resilience4j.readme.io/)
- [DDD Reference](https://www.domainlanguage.com/ddd/reference/)
- [Microservices Patterns](https://microservices.io/patterns/)

## 🤝 Contribuir

Este es tu proyecto de aprendizaje. Siéntete libre de:
- Agregar nuevas funcionalidades
- Mejorar patrones existentes
- Experimentar con diferentes tecnologías
- Compartir tus aprendizajes

## 📝 Checklist de Aprendizaje

Al completar este proyecto, deberías poder:
- [ ] Explicar cuándo usar microservicios vs monolito
- [ ] Implementar SAGA pattern para transacciones distribuidas
- [ ] Configurar y usar Kafka para eventos
- [ ] Garantizar idempotencia en operaciones críticas
- [ ] Implementar Circuit Breaker y Retry
- [ ] Diseñar Aggregates y Bounded Contexts
- [ ] Elegir entre SQL y NoSQL según el caso
- [ ] Usar EXPLAIN para optimizar queries
- [ ] Configurar Dead Letter Queues
- [ ] Monitorear microservicios en producción

¡Buena suerte con tu aprendizaje! 🚀
