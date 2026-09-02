package com.tenanthub.auth.application;

import com.tenanthub.auth.api.AuthResponse;
import com.tenanthub.auth.api.LoginRequest;
import com.tenanthub.auth.api.RegisterOwnerRequest;
import com.tenanthub.auth.infrastructure.JwtTokenService;
import com.tenanthub.common.exception.AuthenticationFailedException;
import com.tenanthub.common.exception.ConflictException;
import com.tenanthub.identity.domain.UserEntity;
import com.tenanthub.identity.domain.UserRepository;
import com.tenanthub.organization.domain.Membership;
import com.tenanthub.organization.domain.MembershipRepository;
import com.tenanthub.organization.domain.Organization;
import com.tenanthub.organization.domain.OrganizationRepository;
import com.tenanthub.organization.domain.OrganizationRole;
import java.text.Normalizer;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final MembershipRepository membershipRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;

    public AuthService(
            UserRepository userRepository,
            OrganizationRepository organizationRepository,
            MembershipRepository membershipRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService
    ) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.membershipRepository = membershipRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
    }

    @Transactional
    public AuthResponse registerOwner(RegisterOwnerRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with that email already exists");
        }

        UserEntity user = new UserEntity(
                normalizedEmail,
                request.displayName().trim(),
                passwordEncoder.encode(request.password())
        );
        Organization organization = new Organization(
                request.organizationName().trim(),
                generateUniqueSlug(request.organizationName()),
                user.getId()
        );
        Membership ownerMembership = new Membership(user, organization, OrganizationRole.OWNER);

        userRepository.save(user);
        organizationRepository.save(organization);
        membershipRepository.save(ownerMembership);

        return jwtTokenService.issueToken(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        UserEntity user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new AuthenticationFailedException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new AuthenticationFailedException("Invalid email or password");
        }

        return jwtTokenService.issueToken(user);
    }

    private String generateUniqueSlug(String organizationName) {
        String baseSlug = slugify(organizationName);
        String candidate = baseSlug;
        int suffix = 1;
        while (organizationRepository.existsBySlug(candidate)) {
            suffix++;
            candidate = baseSlug + "-" + suffix;
        }
        return candidate;
    }

    private String slugify(String organizationName) {
        String normalized = Normalizer.normalize(organizationName, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .trim()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        if (normalized.isBlank()) {
            throw new ConflictException("Organization name must contain letters or numbers");
        }
        return normalized;
    }
}
