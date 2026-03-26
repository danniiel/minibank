package com.minibank.transaction.domain.aggregate;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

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
