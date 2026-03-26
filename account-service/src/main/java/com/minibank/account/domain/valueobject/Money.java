package com.minibank.account.domain.valueobject;

import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;

/**
 * Value Object que representa dinero con su moneda.
 * Inmutable y con lógica de negocio encapsulada.
 */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // Para JPA
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@EqualsAndHashCode
public class Money {
    
    private BigDecimal amount;
    private String currency;
    
    /**
     * Factory method para crear Money de forma segura
     */
    public static Money of(BigDecimal amount, String currency) {
        validateAmount(amount);
        validateCurrency(currency);
        return new Money(amount.setScale(2, RoundingMode.HALF_UP), currency);
    }
    
    public static Money cop(BigDecimal amount) {
        return of(amount, "COP");
    }
    
    public static Money zero(String currency) {
        return of(BigDecimal.ZERO, currency);
    }
    
    /**
     * Suma dos cantidades de dinero.
     * Solo se pueden sumar si son de la misma moneda.
     */
    public Money add(Money other) {
        ensureSameCurrency(other);
        return new Money(
            this.amount.add(other.amount),
            this.currency
        );
    }
    
    /**
     * Resta dos cantidades de dinero
     */
    public Money subtract(Money other) {
        ensureSameCurrency(other);
        return new Money(
            this.amount.subtract(other.amount),
            this.currency
        );
    }
    
    /**
     * Multiplica el dinero por un factor
     */
    public Money multiply(BigDecimal factor) {
        return new Money(
            this.amount.multiply(factor).setScale(2, RoundingMode.HALF_UP),
            this.currency
        );
    }
    
    /**
     * Verifica si es mayor que otra cantidad
     */
    public boolean isGreaterThan(Money other) {
        ensureSameCurrency(other);
        return this.amount.compareTo(other.amount) > 0;
    }
    
    /**
     * Verifica si es mayor o igual que otra cantidad
     */
    public boolean isGreaterThanOrEqual(Money other) {
        ensureSameCurrency(other);
        return this.amount.compareTo(other.amount) >= 0;
    }
    
    /**
     * Verifica si es menor que otra cantidad
     */
    public boolean isLessThan(Money other) {
        ensureSameCurrency(other);
        return this.amount.compareTo(other.amount) < 0;
    }
    
    /**
     * Verifica si es positivo
     */
    public boolean isPositive() {
        return this.amount.compareTo(BigDecimal.ZERO) > 0;
    }
    
    /**
     * Verifica si es negativo
     */
    public boolean isNegative() {
        return this.amount.compareTo(BigDecimal.ZERO) < 0;
    }
    
    /**
     * Verifica si es cero
     */
    public boolean isZero() {
        return this.amount.compareTo(BigDecimal.ZERO) == 0;
    }
    
    private void ensureSameCurrency(Money other) {
        if (!this.currency.equals(other.currency)) {
            throw new IllegalArgumentException(
                String.format("No se pueden operar monedas diferentes: %s y %s", 
                    this.currency, other.currency)
            );
        }
    }
    
    private static void validateAmount(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("El monto no puede ser nulo");
        }
    }
    
    private static void validateCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("La moneda no puede ser nula o vacía");
        }
        try {
            Currency.getInstance(currency);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Código de moneda inválido: " + currency);
        }
    }
    
    @Override
    public String toString() {
        return String.format("%s %s", currency, amount);
    }
}
