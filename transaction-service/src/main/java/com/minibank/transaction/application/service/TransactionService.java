package com.minibank.transaction.application.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
