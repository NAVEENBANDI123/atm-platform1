package com.atm.service;

import com.atm.dto.request.CustomerRegisterRequest;
import com.atm.dto.request.ForgotPasswordRequest;
import com.atm.dto.request.LoginRequest;
import com.atm.dto.request.RefreshTokenRequest;
import com.atm.dto.request.ResetPasswordRequest;
import com.atm.dto.request.VerifyOtpRequest;
import com.atm.dto.response.AuthResponse;
import com.atm.dto.response.CustomerRegistrationResponse;
import com.atm.dto.response.LoginInitResponse;

public interface AuthService {

    /** Customer self-service registration. Lands in PENDING_APPROVAL. No login is issued. */
    CustomerRegistrationResponse registerCustomer(CustomerRegisterRequest request);

    /**
     * Customer login step 1 (username + password). Restricted to
     * {@code USER_TYPE = CUSTOMER} and blocked until APPROVED. When OTP is
     * enabled this emails a code and returns a challenge; otherwise it returns
     * the issued tokens directly.
     */
    LoginInitResponse customerLogin(LoginRequest request);

    /** Employee login step 1 (username + password). Restricted to {@code USER_TYPE = EMPLOYEE}. */
    LoginInitResponse employeeLogin(LoginRequest request);

    /** Customer login step 2: verify the emailed OTP and issue tokens. */
    AuthResponse customerVerifyOtp(VerifyOtpRequest request);

    /** Employee login step 2: verify the emailed OTP and issue tokens. */
    AuthResponse employeeVerifyOtp(VerifyOtpRequest request);

    AuthResponse refresh(RefreshTokenRequest request);

    void logout(RefreshTokenRequest request);

    /** Customer forgot-password: verifies username + mobile, returns a reset token, emails it. */
    String customerForgotPassword(ForgotPasswordRequest request);

    /** Employee forgot-password: verifies username + mobile, returns a reset token, emails it. */
    String employeeForgotPassword(ForgotPasswordRequest request);

    /** Reset password using a reset token issued by either of the forgot-password flows. */
    void resetPassword(ResetPasswordRequest request);
}
