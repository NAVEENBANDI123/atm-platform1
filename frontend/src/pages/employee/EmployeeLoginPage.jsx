import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useDispatch, useSelector } from 'react-redux';
import { Link as RouterLink, Navigate, useNavigate } from 'react-router-dom';
import {
  Alert,
  Box,
  Button,
  Divider,
  IconButton,
  InputAdornment,
  Link,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import VisibilityIcon from '@mui/icons-material/Visibility';
import VisibilityOffIcon from '@mui/icons-material/VisibilityOff';
import LoginIcon from '@mui/icons-material/Login';
import { authApi } from '../../features/auth/authApi.js';
import { setCredentials, selectAuth } from '../../features/auth/authSlice.js';
import { extractError } from '../../utils/error.js';
import AuthLayout from '../../components/AuthLayout.jsx';
import OtpChallengeForm from '../../components/OtpChallengeForm.jsx';

export default function EmployeeLoginPage() {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const { isAuthenticated, user } = useSelector(selectAuth);
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm();
  const [serverError, setServerError] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [challenge, setChallenge] = useState(null);

  if (isAuthenticated && user?.userType === 'EMPLOYEE') {
    return <Navigate to="/employee/dashboard" replace />;
  }

  const onSubmit = async (values) => {
    setServerError('');
    try {
      const { data } = await authApi.employeeLogin(values);
      const payload = data.data;
      if (payload?.otpRequired) {
        setChallenge({
          otpToken: payload.otpToken,
          destination: payload.otpDestination,
          expiresInSeconds: payload.otpExpiresInSeconds,
        });
      } else {
        dispatch(setCredentials(payload.auth));
        navigate('/employee/dashboard', { replace: true });
      }
    } catch (err) {
      setServerError(extractError(err, 'Login failed'));
    }
  };

  const verifyOtp = async (code) => {
    try {
      const { data } = await authApi.employeeVerifyOtp({
        otpToken: challenge.otpToken,
        code,
      });
      dispatch(setCredentials(data.data));
      navigate('/employee/dashboard', { replace: true });
    } catch (err) {
      throw extractError(err, 'Verification failed');
    }
  };

  return (
    <AuthLayout
      variant="employee"
      eyebrow="Employee Portal"
      title={challenge ? 'Verify your identity' : 'Staff sign-in'}
      subtitle={
        challenge
          ? 'We sent a one-time code to keep staff access secure.'
          : 'Approvals, cashier operations, and audit  all one click away.'
      }
    >
      {challenge ? (
        <OtpChallengeForm
          destination={challenge.destination}
          expiresInSeconds={challenge.expiresInSeconds}
          color="secondary"
          onSubmit={verifyOtp}
          onBack={() => {
            setChallenge(null);
            setServerError('');
          }}
        />
      ) : (
        <>
          {serverError && (
            <Alert severity="error" sx={{ mb: 2 }}>
              {serverError}
            </Alert>
          )}
          <form onSubmit={handleSubmit(onSubmit)} noValidate>
            <Stack spacing={2}>
              <TextField
                label="Username"
                fullWidth
                autoComplete="username"
                {...register('username', { required: 'Username is required' })}
                error={Boolean(errors.username)}
                helperText={errors.username?.message}
              />
              <TextField
                label="Password"
                type={showPassword ? 'text' : 'password'}
                fullWidth
                autoComplete="current-password"
                {...register('password', { required: 'Password is required' })}
                error={Boolean(errors.password)}
                helperText={errors.password?.message}
                InputProps={{
                  endAdornment: (
                    <InputAdornment position="end">
                      <IconButton
                        edge="end"
                        onClick={() => setShowPassword((v) => !v)}
                        aria-label="toggle password visibility"
                      >
                        {showPassword ? <VisibilityOffIcon /> : <VisibilityIcon />}
                      </IconButton>
                    </InputAdornment>
                  ),
                }}
              />
              <Button
                type="submit"
                variant="contained"
                color="secondary"
                size="large"
                disabled={isSubmitting}
                startIcon={<LoginIcon />}
              >
                {isSubmitting ? 'Signing in...' : 'Sign In'}
              </Button>
            </Stack>
          </form>

          <Stack
            direction="row"
            justifyContent="flex-end"
            alignItems="center"
            sx={{ mt: 2 }}
          >
            <Link
              component={RouterLink}
              to="/employee/forgot-password"
              underline="hover"
              color="secondary"
            >
              Forgot password?
            </Link>
          </Stack>

          <Divider sx={{ my: 3 }} />

          <Box sx={{ textAlign: 'center' }}>
            <Typography variant="caption" color="text.secondary">
              Customers please use the{' '}
              <Link component={RouterLink} to="/customer/login" underline="hover">
                customer portal
              </Link>
              .
            </Typography>
          </Box>
        </>
      )}
    </AuthLayout>
  );
}
