package com.tenanthub.auth.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.tenanthub.auth.api.LoginRequest;
import com.tenanthub.auth.infrastructure.JwtTokenService;
import com.tenanthub.common.exception.AuthenticationFailedException;
import com.tenanthub.identity.domain.UserEntity;
import com.tenanthub.identity.domain.UserRepository;
import com.tenanthub.organization.domain.MembershipRepository;
import com.tenanthub.organization.domain.OrganizationRepository;
import com.tenanthub.tenant.application.PostgresRlsSessionContext;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {
    @Test
    void unknownAndKnownUsersBothRunPasswordVerification() {
        var users = mock(UserRepository.class);
        var passwords = mock(PasswordEncoder.class);
        var jwt = mock(JwtTokenService.class);
        when(passwords.encode(anyString())).thenReturn("dummy-hash");
        var service = new AuthService(users, mock(OrganizationRepository.class), mock(MembershipRepository.class),
                passwords, jwt, mock(PostgresRlsSessionContext.class));
        when(users.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("known@example.com")).thenReturn(Optional.of(new UserEntity("known@example.com", "Known", "stored-hash")));
        assertThatThrownBy(() -> service.login(new LoginRequest("missing@example.com", "wrong-password")))
                .isInstanceOf(AuthenticationFailedException.class).hasMessage("Invalid email or password");
        assertThatThrownBy(() -> service.login(new LoginRequest("known@example.com", "wrong-password")))
                .isInstanceOf(AuthenticationFailedException.class).hasMessage("Invalid email or password");
        verify(passwords).matches("wrong-password", "dummy-hash");
        verify(passwords).matches("wrong-password", "stored-hash");
        verifyNoInteractions(jwt);
    }
}
