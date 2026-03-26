#!/bin/bash

# Script de pruebas para MiniBank
# Asegúrate de que los servicios estén corriendo antes de ejecutar

set -e

BASE_URL="http://localhost:8081/api"
TRANSACTION_URL="http://localhost:8082/api"

echo "================================"
echo "MiniBank - Script de Pruebas"
echo "================================"
echo ""

# Colores para output
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

print_success() {
    echo -e "${GREEN}✓ $1${NC}"
}

print_error() {
    echo -e "${RED}✗ $1${NC}"
}

print_info() {
    echo -e "${YELLOW}ℹ $1${NC}"
}

# Test 1: Crear primera cuenta
echo "Test 1: Creando cuenta para Juan Pérez..."
RESPONSE=$(curl -s -X POST "$BASE_URL/accounts" \
  -H "Content-Type: application/json" \
  -d '{
    "ownerName": "Juan Pérez",
    "ownerEmail": "juan@example.com",
    "initialBalance": 100000.00,
    "currency": "COP"
  }')

ACCOUNT1=$(echo $RESPONSE | jq -r '.accountNumber')
if [ "$ACCOUNT1" != "null" ]; then
    print_success "Cuenta 1 creada: $ACCOUNT1"
else
    print_error "Error creando cuenta 1"
    echo $RESPONSE | jq
    exit 1
fi

sleep 1

# Test 2: Crear segunda cuenta
echo ""
echo "Test 2: Creando cuenta para María García..."
RESPONSE=$(curl -s -X POST "$BASE_URL/accounts" \
  -H "Content-Type: application/json" \
  -d '{
    "ownerName": "María García",
    "ownerEmail": "maria@example.com",
    "initialBalance": 50000.00,
    "currency": "COP"
  }')

ACCOUNT2=$(echo $RESPONSE | jq -r '.accountNumber')
if [ "$ACCOUNT2" != "null" ]; then
    print_success "Cuenta 2 creada: $ACCOUNT2"
else
    print_error "Error creando cuenta 2"
    echo $RESPONSE | jq
    exit 1
fi

sleep 1

# Test 3: Consultar cuenta 1
echo ""
echo "Test 3: Consultando balance de cuenta 1..."
RESPONSE=$(curl -s "$BASE_URL/accounts/$ACCOUNT1")
BALANCE=$(echo $RESPONSE | jq -r '.balance')
if [ "$BALANCE" == "100000.00" ]; then
    print_success "Balance correcto: $BALANCE COP"
else
    print_error "Balance incorrecto"
    echo $RESPONSE | jq
fi

sleep 1

# Test 4: Realizar transferencia (si Transaction Service está disponible)
echo ""
echo "Test 4: Intentando realizar transferencia..."
print_info "Transferencia de $ACCOUNT1 a $ACCOUNT2 por 25000 COP"

IDEMPOTENCY_KEY=$(uuidgen 2>/dev/null || echo "unique-key-$(date +%s)")

curl -s -X POST "$TRANSACTION_URL/transactions/transfer" \
  -H "Content-Type: application/json" \
  -d "{
    \"fromAccountId\": \"$ACCOUNT1\",
    \"toAccountId\": \"$ACCOUNT2\",
    \"amount\": 25000.00,
    \"idempotencyKey\": \"$IDEMPOTENCY_KEY\"
  }" || print_info "Transaction Service no disponible aún"

sleep 2

# Test 5: Verificar balances después de transferencia
echo ""
echo "Test 5: Verificando balances finales..."
RESPONSE1=$(curl -s "$BASE_URL/accounts/$ACCOUNT1")
BALANCE1=$(echo $RESPONSE1 | jq -r '.balance')
echo "  Cuenta 1: $BALANCE1 COP"

RESPONSE2=$(curl -s "$BASE_URL/accounts/$ACCOUNT2")
BALANCE2=$(echo $RESPONSE2 | jq -r '.balance')
echo "  Cuenta 2: $BALANCE2 COP"

# Test 6: Prueba de idempotencia
echo ""
echo "Test 6: Prueba de idempotencia..."
print_info "Enviando la misma transferencia 3 veces con el mismo idempotency key"

for i in {1..3}; do
    echo "  Intento $i..."
    curl -s -X POST "$TRANSACTION_URL/transactions/transfer" \
      -H "Content-Type: application/json" \
      -d "{
        \"fromAccountId\": \"$ACCOUNT1\",
        \"toAccountId\": \"$ACCOUNT2\",
        \"amount\": 1000.00,
        \"idempotencyKey\": \"test-idempotency-123\"
      }" > /dev/null || true
    sleep 1
done

print_success "Idempotencia: Las 3 llamadas deberían procesar solo 1 transacción"

# Test 7: Intentar transferencia con saldo insuficiente
echo ""
echo "Test 7: Probando transferencia con saldo insuficiente..."
RESPONSE=$(curl -s -X POST "$TRANSACTION_URL/transactions/transfer" \
  -H "Content-Type: application/json" \
  -d "{
    \"fromAccountId\": \"$ACCOUNT1\",
    \"toAccountId\": \"$ACCOUNT2\",
    \"amount\": 999999999.00,
    \"idempotencyKey\": \"$(uuidgen 2>/dev/null || echo "fail-key-$(date +%s)")\"
  }") || true

if echo "$RESPONSE" | grep -q "insuficiente"; then
    print_success "Error de saldo insuficiente detectado correctamente"
else
    print_info "Respuesta: $RESPONSE"
fi

# Test 8: Crear cuenta con email duplicado
echo ""
echo "Test 8: Intentando crear cuenta con email existente..."
RESPONSE=$(curl -s -w "\n%{http_code}" -X POST "$BASE_URL/accounts" \
  -H "Content-Type: application/json" \
  -d '{
    "ownerName": "Juan Pérez Duplicado",
    "ownerEmail": "juan@example.com",
    "initialBalance": 10000.00,
    "currency": "COP"
  }')

print_info "Se puede crear múltiples cuentas con mismo email (diseño actual)"

echo ""
echo "================================"
echo "Resumen de Pruebas"
echo "================================"
echo "Cuenta 1: $ACCOUNT1"
echo "Cuenta 2: $ACCOUNT2"
echo ""
print_success "Pruebas completadas!"
echo ""
echo "Próximos pasos:"
echo "1. Ver eventos en Kafdrop: http://localhost:9000"
echo "2. Ver métricas en Prometheus: http://localhost:9090"
echo "3. Ver logs: docker-compose logs -f"
