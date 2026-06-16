package com.atm.security;

import com.atm.audit.AuditService;
import com.atm.config.AppProperties;
import com.atm.entity.User;
import com.atm.repository.RefreshTokenRepository;
import com.atm.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Server-side enforcement of two session policies layered on top of the
 * stateless JWTs, evaluated on every authenticated request:
 *
 * <ol>
 *   <li><b>Single active session</b> - the {@code sid} carried by the access
 *       token must match the user's current {@code session_id}. A newer login
 *       rotates that id, so tokens from an earlier session stop validating.</li>
 *   <li><b>Idle timeout</b> - if the last activity is older than the configured
 *       window, the session is terminated (id cleared, refresh tokens revoked)
 *       and the request is rejected.</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
public class SessionService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AppProperties appProperties;
    private final AuditService auditService;

    /**
     * Validates the session bound to an access token and, when valid, records
     * activity (throttled). Returns {@code false} when the request must be
     * treated as unauthenticated (mismatched/terminated/idle session).
     */
    @Transactional
    public boolean validateAndTouch(String username, String sessionIdFromToken) {
        AppProperties.Session cfg = appProperties.getSession();
        boolean enforceSingle = cfg.isSingleSessionEnabled();
        int idleMin = cfg.getIdleTimeoutMinutes();

        // Nothing to enforce -> behave like the original stateless filter.
        if (!enforceSingle && idleMin <= 0) {
            return true;
        }

        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) {
            return false;
        }

        // (1) Single active session.
        if (enforceSingle
                && (user.getSessionId() == null || !user.getSessionId().equals(sessionIdFromToken))) {
            return false;
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime lastActive = user.getSessionLastActiveAt();

        // (2) Idle timeout.
        if (idleMin > 0 && lastActive != null && lastActive.plusMinutes(idleMin).isBefore(now)) {
            user.setSessionId(null);
            user.setSessionLastActiveAt(null);
            userRepository.save(user);
            refreshTokenRepository.revokeAllForUser(user);
            auditService.record("SESSION_IDLE_LOGOUT", "USER", String.valueOf(user.getId()),
                    "Session terminated after " + idleMin + " min of inactivity");
            return false;
        }

        // Record activity, but throttle writes to avoid a DB write per request.
        int throttle = Math.max(0, cfg.getActivityWriteThrottleSeconds());
        if (lastActive == null || lastActive.plusSeconds(throttle).isBefore(now)) {
            user.setSessionLastActiveAt(now);
            userRepository.save(user);
        }
        return true;
    }
}
