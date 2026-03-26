package com.minibank.account.domain.event;

import com.minibank.account.domain.valueobject.Money;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Evento que se dispara cuando se crea una nueva cuenta
 */
@Data
@AllArgsConstructor
public class AccountCreatedEvent implements DomainEvent {


    private final String accountNumber;
    private final String ownerName;
    private final String ownerEmail;
    private final Money initialBalance;
    private final LocalDateTime occurredOn;
    
    public AccountCreatedEvent(String accountNumber, String ownerName, 
                              String ownerEmail, Money initialBalance) {
        this.accountNumber = accountNumber;
        this.ownerName = ownerName;
        this.ownerEmail = ownerEmail;
        this.initialBalance = initialBalance;
        this.occurredOn = LocalDateTime.now();
    }

    @Override
    public LocalDateTime occurredOn() {
        return null;
    }

    @Override
    public String eventType() {
        return "AccountCreated";
    }
}
