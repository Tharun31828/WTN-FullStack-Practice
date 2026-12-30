package com.hms.user;

import com.hms.common.ApiException;
import com.hms.common.AuditService;
import com.hms.common.HmsProperties;
import com.hms.patient.Patient;
import com.hms.patient.PatientRepository;
import com.hms.security.JwtService;
import com.hms.security.SecurityUtils;
import com.hms.security.UserPrincipal;
import com.hms.user.UserDtos.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.Year;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final DoctorRepository doctorRepository;
    private final PatientRepository patientRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final HmsProperties properties;
    private final AuditService auditService;

    @Transactional
    public AuthResponse login(LoginRequest req) {
        var auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.email().trim().toLowerCase(), req.password()));
        UserPrincipal principal = (UserPrincipal) auth.getPrincipal();
        User user = userRepository.findByIdAndDeletedAtIsNull(principal.getId())
                .orElseThrow(() -> ApiException.unauthorized("Account not found."));
        auditService.recordWithActor(user.getId(), user.getEmail(), "LOGIN", "USER", user.getId(), "User logged in");
        return issueTokens(user, principal);
    }

    @Transactional
    public AuthResponse registerPatient(RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("An account with this email already exists.");
        }
        Role patientRole = roleRepository.findByName("PATIENT")
                .orElseThrow(() -> ApiException.badRequest("PATIENT role is not configured."));

        User user = userRepository.save(User.builder()
                .email(email)
                .fullName(req.fullName().trim())
                .phone(req.phone())
                .passwordHash(passwordEncoder.encode(req.password()))
                .roles(Set.of(patientRole))
                .active(true)
                .build());

        String[] parts = req.fullName().trim().split("\\s+", 2);
        String first = parts[0];
        String last = parts.length > 1 ? parts[1] : "";
        String mrn = generateMrn();
        patientRepository.save(Patient.builder()
                .mrn(mrn)
                .user(user)
                .firstName(first)
                .lastName(last.isBlank() ? first : last)
                .dateOfBirth(req.dateOfBirth())
                .gender(req.gender())
                .bloodGroup(req.bloodGroup())
                .email(email)
                .phone(req.phone())
                .address(req.address())
                .emergencyContactName(req.emergencyContactName())
                .emergencyContactPhone(req.emergencyContactPhone())
                .consentGiven(true)
                .build());

        auditService.recordWithActor(user.getId(), user.getEmail(), "REGISTER", "PATIENT", mrn, "Self-registered patient");
        return issueTokens(user, new UserPrincipal(user));
    }

    @Transactional
    public AuthResponse refresh(RefreshRequest req) {
        String hash = sha256(req.refreshToken());
        RefreshToken token = refreshTokenRepository.findByTokenHashAndRevokedFalse(hash)
                .orElseThrow(() -> ApiException.unauthorized("Invalid refresh token."));
        if (token.getExpiresAt().isBefore(Instant.now())) {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
            throw ApiException.unauthorized("Refresh token has expired.");
        }
        User user = token.getUser();
        if (!user.isActive() || user.getDeletedAt() != null) {
            throw ApiException.unauthorized("Account is inactive.");
        }
        token.setRevoked(true);
        refreshTokenRepository.save(token);
        return issueTokens(user, new UserPrincipal(user));
    }

    @Transactional
    public void logout() {
        String userId = SecurityUtils.currentUserId();
        refreshTokenRepository.revokeAllByUserId(userId);
        auditService.record("LOGOUT", "USER", userId, "User logged out");
    }

    public UserSummary me() {
        UserPrincipal p = SecurityUtils.currentUser();
        User u = userRepository.findByIdAndDeletedAtIsNull(p.getId())
                .orElseThrow(() -> ApiException.notFound("User not found."));
        return buildSummary(u);
    }

    public UserSummary buildSummary(User u) {
        String doctorId = doctorRepository.findByUserId(u.getId()).map(Doctor::getId).orElse(null);
        String patientId = patientRepository.findByUserId(u.getId()).map(Patient::getId).orElse(null);
        return UserDtos.toSummary(u, doctorId, patientId);
    }

    private AuthResponse issueTokens(User user, UserPrincipal principal) {
        String accessToken = jwtService.generateAccessToken(principal);
        String rawRefresh = UUID.randomUUID() + "-" + UUID.randomUUID();
        refreshTokenRepository.save(RefreshToken.builder()
                .tokenHash(sha256(rawRefresh))
                .user(user)
                .expiresAt(Instant.now().plus(properties.jwt().refreshTokenDays(), ChronoUnit.DAYS))
                .revoked(false)
                .build());
        return new AuthResponse(accessToken, rawRefresh, jwtService.getAccessTokenSeconds(), buildSummary(user));
    }

    public String generateMrn() {
        String year = String.valueOf(Year.now().getValue());
        long count = patientRepository.count() + 1;
        String candidate;
        do {
            candidate = String.format("MRN-%s-%04d", year, count++);
        } while (patientRepository.existsByMrn(candidate));
        return candidate;
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
