import { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import VerifiedUserIcon from '@mui/icons-material/VerifiedUser';

/**
 * Second login step. Collects the emailed one-time code and delegates
 * verification to {@code onSubmit(code)} which must return a promise and
 * reject with a human-readable message string on failure.
 */
export default function OtpChallengeForm({
  destination,
  expiresInSeconds,
  onSubmit,
  onBack,
  color = 'primary',
}) {
  const [code, setCode] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const minutes = expiresInSeconds ? Math.max(1, Math.round(expiresInSeconds / 60)) : null;

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (!code.trim()) {
      setError('Please enter the verification code from your email.');
      return;
    }
    setSubmitting(true);
    try {
      await onSubmit(code.trim());
    } catch (err) {
      setError(typeof err === 'string' ? err : 'Verification failed');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Box>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        Enter the verification code sent to <strong>{destination}</strong>
        {minutes ? `. It expires in about ${minutes} minute(s).` : '.'}
      </Typography>

      {error && (
        <Alert severity="error" sx={{ mb: 2 }}>
          {error}
        </Alert>
      )}

      <form onSubmit={submit} noValidate>
        <Stack spacing={2}>
          <TextField
            label="Verification code"
            fullWidth
            autoFocus
            value={code}
            onChange={(e) => setCode(e.target.value)}
            inputProps={{
              inputMode: 'numeric',
              autoComplete: 'one-time-code',
              maxLength: 8,
            }}
          />
          <Button
            type="submit"
            variant="contained"
            color={color}
            size="large"
            disabled={submitting}
            startIcon={<VerifiedUserIcon />}
          >
            {submitting ? 'Verifying...' : 'Verify & sign in'}
          </Button>
          <Button variant="text" onClick={onBack} disabled={submitting}>
            Back to sign in
          </Button>
        </Stack>
      </form>
    </Box>
  );
}
