package com.minibank.account.application.dto;

import com.minibank.account.domain.aggregate.Account;
import com.minibank.account.domain.aggregate.AccountStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * DTO para respuestas de cuenta
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AccountResponse {
    
    private Long id;
    private String accountNumber;
    private String ownerName;
    private String ownerEmail;
    private BigDecimal balance;
    private String currency;
    private AccountStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    
    /**
     * Factory method para crear desde el Aggregate
     */
    public static AccountResponse fromDomain(Account account) {
        return AccountResponse.builder()
            .id(account.getId())
            .accountNumber(account.getAccountNumber().getValue())
            .ownerName(account.getOwnerName())
            .ownerEmail(account.getOwnerEmail())
            .balance(account.getBalance().getAmount())
            .currency(account.getBalance().getCurrency())
            .status(account.getStatus())
            .createdAt(account.getCreatedAt())
            .updatedAt(account.getUpdatedAt())
            .build();
    }
}
