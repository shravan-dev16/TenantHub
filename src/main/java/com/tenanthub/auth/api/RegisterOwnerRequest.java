package com.tenanthub.auth.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterOwnerRequest(
        @NotBlank
        @Size(max = 120)
        String displayName,
        @NotBlank
        @Email
        @Size(max = 320)
        String email,
        @NotBlank
        @Size(min = 12, max = 72)
        @BcryptPassword
        String password,
        @NotBlank
        @Size(max = 120)
        String organizationName
) {
}
