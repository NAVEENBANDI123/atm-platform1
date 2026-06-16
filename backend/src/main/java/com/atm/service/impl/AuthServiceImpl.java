package com.atm.service.impl;

import com.atm.audit.AuditService;
import com.atm.config.AppProperties;
import com.atm.dto.request.CustomerRegisterRequest;
import com.atm.dto.request.ForgotPasswordRequest;
import com.atm.dto.request.LoginRequest;
import com.atm.dto.request.RefreshTokenRequest;
import com.atm.dto.request.ResetPasswordRequest;
import com.atm.dto.request.VerifyOtpRequest;
import com.atm.dto.response.AuthResponse;
import com.atm.dto.response.CustomerRegistrationResponse;
import com.atm.dto.response.LoginInitResponse;
import com.atm.entity.CustomerProfile;
import com.atm.entity.CustomerStatus;
import com.atm.entity.KycStatus;
import com.atm.entity.RefreshToken;
import com.atm.entity.Role;
import com.atm.entity.RoleName;
import com.atm.entity.User;
import com.atm.entity.UserStatus;
import com.atm.entity.UserType;
import com.atm.exception.BadRequestException;
import com.atm.exception.DuplicateResourceException;
import com.atm.exception.ResourceNotFoundException;
import com.atm.mapper.UserMapper;
import com.atm.repository.CustomerProfileRepository;
import com.atm.repository.RefreshTokenRepository;
import com.atm.repository.RoleRepository;
import com.atm.repository.UserRepository;
import com.atm.security.JwtTokenProvider;
import com.atm.service.AuthService;
import com.atm.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CustomerProfileRepository customerProfileRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final AppProperties appProperties;
    private final AuditService auditService;
    private final UserMapper userMapper;
    private final EmailService emailService;

    // ---------- Customer registration ----------

    @Override
    @Transactional
    public CustomerRegistrationResponse registerCustomer(CustomerRegisterRequest req) {
        if (userRepository.existsByUsername(req.username())) {
            throw new DuplicateResourceException("Username already taken");
        }
        if (userRepository.existsByEmail(req.email())) {
            throw new DuplicateResourceException("Email already registered");
        }
        if (userRepository.existsByMobile(req.mobile())) {
            throw new DuplicateResourceException("Mobile already registered");
        }
        if (customerProfileRepository.existsByAadhaar(req.aadhaar())) {
            throw new DuplicateResourceException("Aadhaar already registered");
        }
        if (customerProfileRepository.existsByPan(req.pan())) {
            throw new DuplicateResourceException("PAN already registered");
        }

        Role customerRole = roleRepository.findByName(RoleName.ROLE_CUSTOMER)
                .orElseThrow(() -> new IllegalStateException("ROLE_CUSTOMER missing; check seed data"));

        String fullName = buildFullName(req.prefix(), req.firstName(), req.middleName(), req.lastName());

        User user = User.builder()
                .username(req.username())
                .email(req.email())
                .mobile(req.mobile())
                .passwordHash(passwordEncoder.encode(req.password()))
                .fullName(fullName)
                .enabled(true)
                .accountLocked(false)
                .userType(UserType.CUSTOMER)
                .status(UserStatus.PENDING_APPROVAL)
                .roles(Set.of(customerRole))
                .build();
        user = userRepository.save(user);

        CustomerProfile profile = CustomerProfile.builder()
                .user(user)
                .prefix(req.prefix())
                .firstName(req.firstName())
                .middleName(req.middleName())
                .lastName(req.lastName())
                .gender(req.gender())
                .dateOfBirth(req.dateOfBirth())
                .aadhaar(req.aadhaar())
                .pan(req.pan())
                .houseNumber(req.houseNumber())
                .street(req.street())
                .area(req.area())
                .city(req.city())
                .state(req.state())
                .country(req.country())
                .postalCode(req.postalCode())
                .kycStatus(KycStatus.PENDING)
                .customerStatus(CustomerStatus.PENDING_APPROVAL)
                .requestedAccountType(req.accountType())
                .submittedAt(LocalDateTime.now())
                .build();
        customerProfileRepository.save(profile);

        auditService.record("CUSTOMER_REGISTER", "USER", String.valueOf(user.getId()),
                "Customer self-registered: " + user.getUsername());

        // ----- Notify customer & admins (asynchronous) -----
        Map<String, Object> customerVars = new HashMap<>();
        customerVars.put("name", fullName);
        customerVars.put("username", user.getUsername());
        emailService.send(
                user.getEmail(),
                "Your account application has been received",
                "customer-registration-submitted",
                customerVars);

        Map<String, Object> adminVars = new HashMap<>();
        adminVars.put("name", fullName);
        adminVars.put("username", user.getUsername());
        adminVars.put("email", user.getEmail());
        adminVars.put("mobile", user.getMobile());
        for (String admin : appProperties.getMail().getAdminRecipients()) {
            emailService.send(admin,
                    "New customer awaiting approval: " + user.getUsername(),
                    "admin-customer-pending", adminVars);
        }

        return CustomerRegistrationResponse.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .status(user.getStatus().name())
                .message("Your account application has been submitted successfully and is waiting for approval.")
                .build();
    }

    // ---------- Logins ----------

    @Override
    @Transactional
    public LoginInitResponse customerLogin(LoginRequest request) {
        User user = authenticate(request);
        if (user.getUserType() != UserType.CUSTOMER) {
            throw new BadRequestException("Please use the employee portal to sign in.");
        }
        switch (user.getStatus()) {
            case PENDING_APPROVAL ->
                    throw new BadRequestException(
                            "Your account is awaiting approval. You will receive an email once it is approved.");
            case REJECTED ->
                    throw new BadRequestException(
                            "Your registration was rejected. Please contact support for assistance.");
            case SUSPENDED ->
                    throw new BadRequestException("Your account is suspended. Please contact support.");
            case DISABLED ->
                    throw new BadRequestException("Your account is disabled.");
            case ACTIVE -> { /* allow */ }
        }
        return beginLogin(user, UserType.CUSTOMER);
    }

    @Override
    @Transactional
    public LoginInitResponse employeeLogin(LoginRequest request) {
        User user = authenticate(request);
        if (user.getUserType() != UserType.EMPLOYEE) {
            throw new BadRequestException("Please use the customer portal to sign in.");
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new BadRequestException("Your employee account is " + user.getStatus().name().toLowerCase()
                    + ". Please contact your administrator.");
        }
        return beginLogin(user, UserType.EMPLOYEE);
    }

    @Override
    @Transactional
    public AuthResponse customerVerifyOtp(VerifyOtpRequest request) {
        return verifyOtp(request, UserType.CUSTOMER);
    }

    @Override
    @Transactional
    public AuthResponse employeeVerifyOtp(VerifyOtpRequest request) {
        return verifyOtp(request, UserType.EMPLOYEE);
    }

    // ---------- Refresh / logout ----------

    @Override
    @Transactional
    public AuthResponse refresh(RefreshTokenRequest request) {
        RefreshToken stored = refreshTokenRepository.findByToken(request.refreshToken())
                .orElseThrow(() -> new BadRequestException("Invalid refresh token"));
        if (stored.isRevoked() || stored.isExpired()) {
            throw new BadRequestException("Refresh token expired or revoked");
        }
        User user = stored.getUser();

        // Idle timeout: if the session has been inactive too long, terminate it.
        int idleMin = appProperties.getSession().getIdleTimeoutMinutes();
        if (idleMin > 0 && user.getSessionLastActiveAt() != null
                && user.getSessionLastActiveAt().plusMinutes(idleMin).isBefore(LocalDateTime.now())) {
            endSession(user);
            auditService.record("SESSION_IDLE_LOGOUT", "USER", String.valueOf(user.getId()),
                    "Session expired after " + idleMin + " min of inactivity");
            throw new BadRequestException("Your session expired due to inactivity. Please sign in again.");
        }

        // A refresh is activity: keep the session alive and re-bind the access token to it.
        user.setSessionLastActiveAt(LocalDateTime.now());
        userRepository.save(user);

        String accessToken = tokenProvider.generateAccessToken(
                user.getUsername(), roleNames(user), user.getSessionId());

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(stored.getToken())
                .tokenType("Bearer")
                .expiresInMs(tokenProvider.getAccessTokenExpirationMs())
                .user(userMapper.toResponse(user))
                .build();
    }

    @Override
    @Transactional
    public void logout(RefreshTokenRequest request) {
        refreshTokenRepository.findByToken(request.refreshToken()).ifPresent(token -> {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
            User user = token.getUser();
            user.setSessionId(null);
            user.setSessionLastActiveAt(null);
            userRepository.save(user);
            auditService.record("LOGOUT", "USER", String.valueOf(user.getId()), null);
        });
    }

    // ---------- Forgot / reset password ----------

    @Override
    @Transactional(readOnly = true)
    public String customerForgotPassword(ForgotPasswordRequest request) {
        return issueResetToken(request, UserType.CUSTOMER, "Customer password reset request");
    }

    @Override
    @Transactional(readOnly = true)
    public String employeeForgotPassword(ForgotPasswordRequest request) {
        return issueResetToken(request, UserType.EMPLOYEE, "Employee password reset request");
    }

    private String issueResetToken(ForgotPasswordRequest request, UserType expectedType,
                                   String emailSubject) {
        User user = userRepository.findByUsernameAndMobile(request.username(), request.mobile())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No account matches the provided username and mobile"));
        if (user.getUserType() != expectedType) {
            throw new BadRequestException(expectedType == UserType.CUSTOMER
                    ? "This username is not a customer account. Use the employee portal instead."
                    : "This username is not an employee account. Use the customer portal instead.");
        }
        String resetToken = tokenProvider.generateAccessToken(user.getUsername(), List.of("PWD_RESET"));
        auditService.record("FORGOT_PASSWORD", "USER", String.valueOf(user.getId()),
                expectedType.name() + " requested password reset");

        emailService.send(user.getEmail(), emailSubject, "customer-password-reset",
                Map.of("name", user.getFullName(), "resetToken", resetToken));
        return resetToken;
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        if (!tokenProvider.isValid(request.resetToken())) {
            throw new BadRequestException("Invalid or expired reset token");
        }
        String username = tokenProvider.getUsername(request.resetToken());
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setFailedAttempts(0);
        user.setAccountLocked(false);
        user.setLockTime(null);
        userRepository.save(user);

        refreshTokenRepository.revokeAllForUser(user);
        auditService.record("RESET_PASSWORD", "USER", String.valueOf(user.getId()), null);

        emailService.send(user.getEmail(),
                "Your password has been changed",
                "customer-password-changed",
                Map.of("name", user.getFullName()));
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private User authenticate(LoginRequest request) {
        User user = userRepository.findByUsername(request.username())
                .orElseThrow(() -> new BadRequestException("Invalid username or password"));

        if (isLocked(user)) {
            throw new BadRequestException(
                    "Account is locked due to too many failed attempts. Try again later.");
        }
        if (!user.isEnabled()) {
            throw new BadRequestException("Account is disabled");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            registerFailedAttempt(user);
            throw new BadRequestException("Invalid username or password");
        }
        // success -> reset counters
        user.setFailedAttempts(0);
        user.setAccountLocked(false);
        user.setLockTime(null);
        userRepository.save(user);
        return user;
    }

    private static final String OTP_PURPOSE = "OTP_LOGIN";
    private static final SecureRandom RNG = new SecureRandom();

    /** Step 1 outcome: send an OTP challenge (2FA on) or issue tokens directly (2FA off). */
    private LoginInitResponse beginLogin(User user, UserType expectedType) {
        if (!appProperties.getOtp().isEnabled()) {
            auditService.record("LOGIN_SUCCESS", "USER", String.valueOf(user.getId()),
                    expectedType.name() + " login (OTP disabled): " + user.getUsername());
            return LoginInitResponse.builder()
                    .otpRequired(false)
                    .auth(startSessionAndBuildAuth(user))
                    .build();
        }

        AppProperties.Otp otp = appProperties.getOtp();
        String code = generateNumericCode(otp.getLength());
        user.setOtpCodeHash(passwordEncoder.encode(code));
        user.setOtpExpiresAt(LocalDateTime.now().plusSeconds(otp.getTtlSeconds()));
        user.setOtpAttempts(0);
        userRepository.save(user);

        String challenge = tokenProvider.generatePurposeToken(
                user.getUsername(), OTP_PURPOSE, otp.getChallengeTtlSeconds() * 1000L);

        emailService.send(user.getEmail(),
                "Your login verification code",
                "login-otp",
                Map.of("name", user.getFullName(),
                        "code", code,
                        "minutes", Math.max(1, otp.getTtlSeconds() / 60)));

        auditService.record("LOGIN_OTP_SENT", "USER", String.valueOf(user.getId()),
                expectedType.name() + " OTP sent to " + maskEmail(user.getEmail()));

        return LoginInitResponse.builder()
                .otpRequired(true)
                .otpToken(challenge)
                .otpDestination(maskEmail(user.getEmail()))
                .otpExpiresInSeconds(otp.getTtlSeconds())
                .build();
    }

    /** Step 2: validate the emailed code against the challenge token, then issue tokens. */
    private AuthResponse verifyOtp(VerifyOtpRequest request, UserType expectedType) {
        String token = request.otpToken();
        if (!tokenProvider.isValid(token) || !OTP_PURPOSE.equals(tokenProvider.getPurpose(token))) {
            throw new BadRequestException("Your verification session has expired. Please sign in again.");
        }
        String username = tokenProvider.getUsername(token);
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new BadRequestException("Invalid verification request."));
        if (user.getUserType() != expectedType) {
            throw new BadRequestException("Please use the correct portal to sign in.");
        }
        if (user.getOtpCodeHash() == null || user.getOtpExpiresAt() == null) {
            throw new BadRequestException("No pending verification. Please sign in again.");
        }
        if (LocalDateTime.now().isAfter(user.getOtpExpiresAt())) {
            clearOtp(user);
            userRepository.save(user);
            throw new BadRequestException("Your code has expired. Please sign in again.");
        }
        if (user.getOtpAttempts() >= appProperties.getOtp().getMaxAttempts()) {
            clearOtp(user);
            userRepository.save(user);
            throw new BadRequestException("Too many incorrect attempts. Please sign in again.");
        }
        if (!passwordEncoder.matches(request.code(), user.getOtpCodeHash())) {
            user.setOtpAttempts(user.getOtpAttempts() + 1);
            userRepository.save(user);
            auditService.record("LOGIN_OTP_FAILED", "USER", String.valueOf(user.getId()),
                    "Incorrect OTP, attempt " + user.getOtpAttempts());
            throw new BadRequestException("Incorrect verification code.");
        }

        clearOtp(user);
        AuthResponse auth = startSessionAndBuildAuth(user);
        auditService.record("LOGIN_SUCCESS", "USER", String.valueOf(user.getId()),
                expectedType.name() + " login (OTP verified): " + user.getUsername());
        return auth;
    }

    private void clearOtp(User user) {
        user.setOtpCodeHash(null);
        user.setOtpExpiresAt(null);
        user.setOtpAttempts(0);
    }

    /**
     * Opens a fresh single active session for the user (revoking any previous
     * one) and returns access + refresh tokens. The access token carries the
     * new session id so older tokens become unusable.
     */
    private AuthResponse startSessionAndBuildAuth(User user) {
        if (appProperties.getSession().isSingleSessionEnabled()) {
            // Terminate any previous session: its refresh tokens are revoked and,
            // because the session id below changes, its access tokens stop validating.
            refreshTokenRepository.revokeAllForUser(user);
        }
        String sessionId = UUID.randomUUID().toString().replace("-", "");
        user.setSessionId(sessionId);
        user.setSessionLastActiveAt(LocalDateTime.now());
        userRepository.save(user);

        String accessToken = tokenProvider.generateAccessToken(
                user.getUsername(), roleNames(user), sessionId);
        RefreshToken refreshToken = createRefreshToken(user);
        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken.getToken())
                .tokenType("Bearer")
                .expiresInMs(tokenProvider.getAccessTokenExpirationMs())
                .user(userMapper.toResponse(user))
                .build();
    }

    /** Ends a session: clears the session id and revokes all refresh tokens. */
    private void endSession(User user) {
        user.setSessionId(null);
        user.setSessionLastActiveAt(null);
        userRepository.save(user);
        refreshTokenRepository.revokeAllForUser(user);
    }

    private static String generateNumericCode(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(RNG.nextInt(10));
        }
        return sb.toString();
    }

    private static String maskEmail(String email) {
        if (email == null || !email.contains("@")) {
            return "your registered email";
        }
        int at = email.indexOf('@');
        String local = email.substring(0, at);
        String domain = email.substring(at);
        String shown = local.isEmpty() ? "" : local.substring(0, 1);
        return shown + "***" + domain;
    }

    private RefreshToken createRefreshToken(User user) {
        RefreshToken token = RefreshToken.builder()
                .user(user)
                .token(UUID.randomUUID().toString())
                .expiryDate(Instant.now().plusMillis(
                        appProperties.getJwt().getRefreshTokenExpirationMs()))
                .revoked(false)
                .build();
        return refreshTokenRepository.save(token);
    }

    private List<String> roleNames(User user) {
        return user.getRoles().stream().map(r -> r.getName().name()).toList();
    }

    private boolean isLocked(User user) {
        if (!user.isAccountLocked()) {
            return false;
        }
        LocalDateTime lockTime = user.getLockTime();
        if (lockTime == null) {
            return true;
        }
        LocalDateTime unlockAt = lockTime.plusMinutes(appProperties.getSecurity().getLockDurationMinutes());
        if (LocalDateTime.now().isAfter(unlockAt)) {
            user.setAccountLocked(false);
            user.setFailedAttempts(0);
            user.setLockTime(null);
            userRepository.save(user);
            return false;
        }
        return true;
    }

    private void registerFailedAttempt(User user) {
        int attempts = user.getFailedAttempts() + 1;
        user.setFailedAttempts(attempts);
        if (attempts >= appProperties.getSecurity().getMaxFailedAttempts()) {
            user.setAccountLocked(true);
            user.setLockTime(LocalDateTime.now());
            auditService.record("ACCOUNT_LOCKED", "USER", String.valueOf(user.getId()),
                    "Locked after " + attempts + " failed attempts");
        }
        userRepository.save(user);
    }

    private static String buildFullName(String prefix, String first, String middle, String last) {
        StringBuilder sb = new StringBuilder();
        if (prefix != null && !prefix.isBlank()) sb.append(prefix).append(' ');
        sb.append(first.trim());
        if (middle != null && !middle.isBlank()) sb.append(' ').append(middle.trim());
        sb.append(' ').append(last.trim());
        return sb.toString();
    }
}
