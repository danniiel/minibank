package com.minibank.account.domain.repository;

import com.minibank.account.domain.aggregate.Account;
import com.minibank.account.domain.valueobject.AccountNumber;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;

/**
 * Repositorio para el Aggregate Root Account
 */
@Repository
public interface AccountRepository extends JpaRepository<Account, Long> {
    
    /**
     * Busca una cuenta por su número
     */
    @Query("SELECT a FROM Account a WHERE a.accountNumber.value = :accountNumber")
    Optional<Account> findByAccountNumber(@Param("accountNumber") String accountNumber);
    
    /**
     * Busca una cuenta por su número con lock pesimista
     * Útil para operaciones transaccionales que requieren exclusividad
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.accountNumber.value = :accountNumber")
    Optional<Account> findByAccountNumberWithLock(@Param("accountNumber") String accountNumber);
    
    /**
     * Verifica si existe una cuenta con el email dado
     */
    boolean existsByOwnerEmail(String ownerEmail);
    
    /**
     * Encuentra todas las cuentas de un propietario por email
     */
    @Query("SELECT a FROM Account a WHERE a.ownerEmail = :email")
    java.util.List<Account> findByOwnerEmail(@Param("email") String email);
}
