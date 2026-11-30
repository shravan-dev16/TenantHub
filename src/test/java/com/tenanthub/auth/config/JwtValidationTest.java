package com.tenanthub.auth.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.tenanthub.auth.infrastructure.JwtTokenService;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwsHeader;

class JwtValidationTest {
    private final SecurityConfiguration configuration = new SecurityConfiguration();
    private final JwtProperties properties = new JwtProperties("tenanthub", "test-secret-at-least-thirty-two-bytes-long", Duration.ofMinutes(30));

    @Test
    void rejectsTokenFromAnotherIssuer() {
        var key = configuration.jwtSecretKey(properties);
        var encoder = configuration.jwtEncoder(key);
        var decoder = configuration.jwtDecoder(key, properties);
        var claims = JwtClaimsSet.builder().issuer("other").subject("subject")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsMalformedSubject() {
        var decoder = mock(org.springframework.security.oauth2.jwt.JwtDecoder.class);
        var jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject("invalid").build();
        org.mockito.Mockito.when(decoder.decode("token")).thenReturn(jwt);
        var service = new JwtTokenService(mock(org.springframework.security.oauth2.jwt.JwtEncoder.class), decoder, properties);
        assertThatThrownBy(() -> service.parse("token")).isInstanceOf(BadJwtException.class);
    }

    @Test
    void rejectsSignedTokenWithoutExpiration() {
        var key = configuration.jwtSecretKey(properties);
        var claims = JwtClaimsSet.builder().issuer("tenanthub").subject(java.util.UUID.randomUUID().toString()).build();
        String token = configuration.jwtEncoder(key).encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        assertThatThrownBy(() -> configuration.jwtDecoder(key, properties).decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsWeakSecretAndInvalidLifetime() {
        assertThatThrownBy(() -> configuration.jwtSecretKey(new JwtProperties("issuer", "short", Duration.ofMinutes(1))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> configuration.jwtSecretKey(new JwtProperties("issuer", "01234567890123456789012345678901", Duration.ZERO)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
