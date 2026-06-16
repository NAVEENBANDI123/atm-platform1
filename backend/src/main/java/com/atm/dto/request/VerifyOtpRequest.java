package com.atm.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * Second login step: present the emailed one-time code along with the
 * challenge token returned by the first step.
 */
public record VerifyOtpRequest(
        @NotBlank(message = "Challenge token is required")
        String otpToken,

        @NotBlank(message = "Verification code is required")
        String code
) {
}
