package com.minibank.account.domain.event;

import com.minibank.account.domain.valueobject.Money;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Evento que se dispara cuando se acredita dinero en una cuenta
 */
@Data
@AllArgsConstructor
public class BalanceCreditedEvent implements DomainEvent {
    
    private final String accountNumber;
    private final Money amount;
    private final Money newBalance;
    private final String transactionId;
    private final LocalDateTime occurredOn;
    
    public BalanceCreditedEvent(String accountNumber, Money amount, 
                               Money newBalance, String transactionId) {
        this.accountNumber = accountNumber;
        this.amount = amount;
        this.newBalance = newBalance;
        this.transactionId = transactionId;
        this.occurredOn = LocalDateTime.now();
    }

    @Override
    public LocalDateTime occurredOn() {
        return null;
    }

    @Override
    public String eventType() {
        return "BalanceCredited";
    }
}
