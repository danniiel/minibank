package com.minibank.account.application.service;

import java.math.BigDecimal;

import com.minibank.account.application.dto.AccountResponse;
import com.minibank.account.application.dto.CreateAccountRequest;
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
