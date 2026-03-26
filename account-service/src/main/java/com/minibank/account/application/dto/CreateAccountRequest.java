package com.minibank.account.application.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * DTO para crear una nueva cuenta
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateAccountRequest {
    
    @NotBlank(message = "El nombre del propietario es obligatorio")
    private String ownerName;
    
    @NotBlank(message = "El email es obligatorio")
    @Email(message = "El email debe ser válido")
    private String ownerEmail;
    
    @NotNull(message = "El balance inicial es obligatorio")
    @Positive(message = "El balance inicial debe ser positivo")
    private BigDecimal initialBalance;
    
    @NotBlank(message = "La moneda es obligatoria")
    private String currency;
}
