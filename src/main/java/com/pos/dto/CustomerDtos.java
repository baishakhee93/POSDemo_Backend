package com.pos.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class CustomerDtos {

    private CustomerDtos() {}

    public record CustomerRequest(
            @NotBlank(message = "Customer name is required")
            @Size(max = 120)
            String name,

            @Size(max = 30)
            String phone,

            @Email(message = "Email must be valid")
            @Size(max = 150)
            String email
    ) {}

    public record CustomerResponse(
            Long id,
            String name,
            String phone,
            String email,
            Integer loyaltyPoints,
            Instant createdAt
    ) {}
}
