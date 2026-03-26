package com.minibank.account.domain.valueobject;

import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Value Object que representa un número de cuenta único.
 * Inmutable.
 */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@EqualsAndHashCode
public class AccountNumber {
    
    private String value;
    
    private AccountNumber(String value) {
        this.value = value;
    }
    
    /**
     * Genera un nuevo número de cuenta único
     */
    public static AccountNumber generate() {
        String uuid = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return new AccountNumber("ACC" + uuid.toUpperCase());
    }
    
    /**
     * Crea un AccountNumber desde un string existente
     */
    public static AccountNumber of(String value) {
        validate(value);
        return new AccountNumber(value);
    }
    
    private static void validate(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("El número de cuenta no puede ser nulo o vacío");
        }
        if (!value.matches("^ACC[A-Z0-9]{12}$")) {
            throw new IllegalArgumentException("Formato de número de cuenta inválido: " + value);
        }
    }
    
    @Override
    public String toString() {
        return value;
    }
}
