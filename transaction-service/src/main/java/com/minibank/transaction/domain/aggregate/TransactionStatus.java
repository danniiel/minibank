package com.minibank.transaction.domain.aggregate;

public enum TransactionStatus {
    INITIATED,      // 1. Transferencia iniciada
    DEBITED,        // 2. Dinero debitado de cuenta origen
    COMPLETED,      // 3. Dinero acreditado en cuenta destino (ÉXITO)
    FAILED,         // X. Falló en algún paso
    COMPENSATED     // Rollback realizado
}
