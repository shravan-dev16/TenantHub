package com.tenanthub.auth.api;

import java.time.Instant;
import java.util.UUID;

public record AuthResponse(
        UUID userId,
        String email,
        String accessToken,
        Instant expiresAt
) {
}
