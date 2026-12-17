package com.retailflow.auth.dto;

import java.util.UUID;
import jakarta.validation.constraints.*;
public final class AuthDtos {
    private AuthDtos() {
    }
    public record Login(@NotBlank @Size(max=80) String username, @NotBlank @Size(max=100) String password) {
    }
    public record Employee(UUID id, String username, String displayName) {
    }
    public record Token(String token, long expiresAt, UUID userId, String username, String displayName, String role) {
    }
}
