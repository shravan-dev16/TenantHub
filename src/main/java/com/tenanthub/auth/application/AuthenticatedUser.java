package com.tenanthub.auth.application;

import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        String email
) {
}
