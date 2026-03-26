package com.minibank.account.domain.aggregate;

/**
 * Estados posibles de una cuenta bancaria
 */
public enum AccountStatus {
    /**
     * Cuenta activa - puede realizar todas las operaciones
     */
    ACTIVE,
    
    /**
     * Cuenta suspendida temporalmente - no puede realizar operaciones
     */
    SUSPENDED,
    
    /**
     * Cuenta cerrada permanentemente - no puede realizar operaciones
     */
    CLOSED
}
