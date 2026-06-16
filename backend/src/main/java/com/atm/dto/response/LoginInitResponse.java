package com.atm.dto.response;

import lombok.Builder;

/**
 * Result of the first login step (username + password).
 *
 * <ul>
 *   <li>When OTP is enabled: {@code otpRequired = true}, and the caller must
 *       call {@code /verify-otp} with {@link #otpToken} and the emailed code.
 *       {@link #auth} is {@code null}.</li>
 *   <li>When OTP is disabled: {@code otpRequired = false} and {@link #auth}
 *       holds the issued access/refresh tokens directly.</li>
 * </ul>
 */
@Builder
public record LoginInitResponse(
        boolean otpRequired,
        String otpToken,
        String otpDestination,
        int otpExpiresInSeconds,
        AuthResponse auth
) {
}
