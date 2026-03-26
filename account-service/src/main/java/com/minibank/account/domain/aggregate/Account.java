package com.minibank.account.domain.aggregate;

import com.minibank.account.domain.event.AccountCreatedEvent;
import com.minibank.account.domain.event.BalanceDebitedEvent;
import com.minibank.account.domain.event.BalanceCreditedEvent;
import com.minibank.account.domain.event.DomainEvent;
import com.minibank.account.domain.valueobject.AccountNumber;
import com.minibank.account.domain.valueobject.Money;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * AGGREGATE ROOT: Account
 * 
 * Representa una cuenta bancaria.
 * Toda modificación debe pasar por este Aggregate Root para mantener invariantes.
 * 
 * Invariantes (reglas de negocio):
 * 1. El balance nunca puede ser negativo (según mínimo configurado)
 * 2. Solo se pueden hacer operaciones en cuentas activas
 * 3. El owner no puede ser nulo o vacío
 */
@Entity
@Table(name = "accounts", indexes = {
    @Index(name = "idx_account_number", columnList = "value", unique = true),
    @Index(name = "idx_owner_email", columnList = "ownerEmail")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // Para JPA
public class Account {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Embedded
    @AttributeOverride(name = "value", column = @Column(name = "account_number", unique = true, nullable = false))
    private AccountNumber accountNumber;
    
    @Column(nullable = false)
    private String ownerName;
    
    @Column(nullable = false)
    private String ownerEmail;
    
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "amount", column = @Column(name = "balance_amount")),
        @AttributeOverride(name = "currency", column = @Column(name = "balance_currency"))
    })
    private Money balance;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus status;
    
    @Column(nullable = false)
    private LocalDateTime createdAt;
    
    @Column(nullable = false)
    private LocalDateTime updatedAt;
    
    @Version
    private Long version; // Optimistic locking
    
    // Domain Events - no persisten en BD
    @Transient
    private final List<DomainEvent> domainEvents = new ArrayList<>();
    
    /**
     * Factory method para crear una nueva cuenta
     */
    public static Account create(String ownerName, String ownerEmail, Money initialBalance) {
        Account account = new Account();
        account.accountNumber = AccountNumber.generate();
        account.ownerName = validateOwnerName(ownerName);
        account.ownerEmail = validateOwnerEmail(ownerEmail);
        account.balance = initialBalance;
        account.status = AccountStatus.ACTIVE;
        account.createdAt = LocalDateTime.now();
        account.updatedAt = LocalDateTime.now();
        
        // Validar balance inicial
        account.validateMinimumBalance();
        
        // Registrar evento de dominio
        account.registerEvent(new AccountCreatedEvent(
            account.accountNumber.getValue(),
            ownerName,
            ownerEmail,
            initialBalance
        ));
        
        return account;
    }
    
    /**
     * Debita (resta) dinero de la cuenta
     * 
     * @param amount Cantidad a debitar
     * @param transactionId ID de la transacción para idempotencia
     * @throws IllegalStateException si la cuenta no está activa
     * @throws IllegalArgumentException si el balance resultante sería negativo
     */
    public void debit(Money amount, String transactionId) {
        validateActiveStatus();
        validateSameCurrency(amount);
        
        if (amount.isNegative() || amount.isZero()) {
            throw new IllegalArgumentException("El monto a debitar debe ser positivo");
        }
        
        Money newBalance = this.balance.subtract(amount);
        
        if (newBalance.isNegative()) {
            throw new IllegalArgumentException(
                String.format("Saldo insuficiente. Balance actual: %s, Intento de débito: %s",
                    this.balance, amount)
            );
        }
        
        this.balance = newBalance;
        this.updatedAt = LocalDateTime.now();
        
        // Registrar evento de dominio
        registerEvent(new BalanceDebitedEvent(
            this.accountNumber.getValue(),
            amount,
            this.balance,
            transactionId
        ));
    }
    
    /**
     * Acredita (suma) dinero a la cuenta
     * 
     * @param amount Cantidad a acreditar
     * @param transactionId ID de la transacción para idempotencia
     */
    public void credit(Money amount, String transactionId) {
        validateActiveStatus();
        validateSameCurrency(amount);
        
        if (amount.isNegative() || amount.isZero()) {
            throw new IllegalArgumentException("El monto a acreditar debe ser positivo");
        }
        
        Money oldBalance = this.balance;
        this.balance = this.balance.add(amount);
        this.updatedAt = LocalDateTime.now();
        
        // Registrar evento de dominio
        registerEvent(new BalanceCreditedEvent(
            this.accountNumber.getValue(),
            amount,
            this.balance,
            transactionId
        ));
    }
    
    /**
     * Suspende la cuenta
     */
    public void suspend() {
        if (this.status == AccountStatus.SUSPENDED) {
            return; // Ya está suspendida
        }
        this.status = AccountStatus.SUSPENDED;
        this.updatedAt = LocalDateTime.now();
    }
    
    /**
     * Activa la cuenta
     */
    public void activate() {
        if (this.status == AccountStatus.ACTIVE) {
            return; // Ya está activa
        }
        this.status = AccountStatus.ACTIVE;
        this.updatedAt = LocalDateTime.now();
    }
    
    /**
     * Cierra la cuenta permanentemente
     */
    public void close() {
        validateActiveStatus();
        
        if (this.balance.isPositive()) {
            throw new IllegalStateException(
                "No se puede cerrar una cuenta con balance positivo. Debe retirar todos los fondos primero."
            );
        }
        
        this.status = AccountStatus.CLOSED;
        this.updatedAt = LocalDateTime.now();
    }
    
    // Métodos de validación
    
    private void validateActiveStatus() {
        if (this.status != AccountStatus.ACTIVE) {
            throw new IllegalStateException(
                String.format("La cuenta %s no está activa (estado actual: %s)", 
                    accountNumber.getValue(), status)
            );
        }
    }
    
    private void validateSameCurrency(Money amount) {
        if (!this.balance.getCurrency().equals(amount.getCurrency())) {
            throw new IllegalArgumentException(
                String.format("La moneda de la operación (%s) no coincide con la moneda de la cuenta (%s)",
                    amount.getCurrency(), this.balance.getCurrency())
            );
        }
    }
    
    private void validateMinimumBalance() {
        // En un caso real, esto vendría de configuración
        Money minimumBalance = Money.zero(balance.getCurrency());
        if (balance.isLessThan(minimumBalance)) {
            throw new IllegalArgumentException(
                String.format("El balance inicial (%s) no puede ser menor que el mínimo permitido (%s)",
                    balance, minimumBalance)
            );
        }
    }
    
    private static String validateOwnerName(String ownerName) {
        if (ownerName == null || ownerName.isBlank()) {
            throw new IllegalArgumentException("El nombre del propietario no puede ser nulo o vacío");
        }
        if (ownerName.length() < 3 || ownerName.length() > 100) {
            throw new IllegalArgumentException("El nombre del propietario debe tener entre 3 y 100 caracteres");
        }
        return ownerName.trim();
    }
    
    private static String validateOwnerEmail(String ownerEmail) {
        if (ownerEmail == null || ownerEmail.isBlank()) {
            throw new IllegalArgumentException("El email del propietario no puede ser nulo o vacío");
        }
        if (!ownerEmail.matches("^[A-Za-z0-9+_.-]+@(.+)$")) {
            throw new IllegalArgumentException("Email inválido: " + ownerEmail);
        }
        return ownerEmail.toLowerCase().trim();
    }
    
    // Gestión de Domain Events
    
    private void registerEvent(DomainEvent event) {
        this.domainEvents.add(event);
    }
    
    public List<DomainEvent> getDomainEvents() {
        return Collections.unmodifiableList(domainEvents);
    }
    
    public void clearDomainEvents() {
        this.domainEvents.clear();
    }
}
