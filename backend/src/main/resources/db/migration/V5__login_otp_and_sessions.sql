-- =====================================================================
-- V5: Login OTP (two-factor) + server-side session controls
--   * users.otp_*               -> short-lived login one-time-password
--   * users.session_id          -> identifies the single active session
--   * users.session_last_active -> drives the idle (inactivity) timeout
-- Purely additive; safe for existing rows.
-- =====================================================================
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS otp_code_hash          VARCHAR(100),
    ADD COLUMN IF NOT EXISTS otp_expires_at         TIMESTAMP,
    ADD COLUMN IF NOT EXISTS otp_attempts           INT       NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS session_id             VARCHAR(64),
    ADD COLUMN IF NOT EXISTS session_last_active_at TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_users_session_id ON users(session_id);
