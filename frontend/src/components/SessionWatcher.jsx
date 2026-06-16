import { useEffect, useRef } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { useNavigate } from 'react-router-dom';
import { selectAuth, logout } from '../features/auth/authSlice.js';
import { authApi } from '../features/auth/authApi.js';

// Auto-logout after this much inactivity.
const IDLE_MS = 10 * 60 * 1000;

const ACTIVITY_EVENTS = [
  'mousemove',
  'mousedown',
  'keydown',
  'touchstart',
  'scroll',
  'click',
];

/**
 * Logs the user out after 10 minutes with no interaction. Any of the listed
 * activity events resets the timer. Also catches the case where the tab was
 * backgrounded/asleep past the idle window. Rendered once at the app root.
 */
export default function SessionWatcher() {
  const { isAuthenticated, refreshToken, user } = useSelector(selectAuth);
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const timerRef = useRef(null);
  const lastActivityRef = useRef(Date.now());

  useEffect(() => {
    if (!isAuthenticated) {
      return undefined;
    }

    const doLogout = () => {
      // Best-effort server-side logout (revokes the refresh token / session).
      if (refreshToken) {
        const fn =
          user?.userType === 'EMPLOYEE'
            ? authApi.employeeLogout
            : authApi.customerLogout;
        Promise.resolve(fn(refreshToken)).catch(() => {});
      }
      dispatch(logout());
      const target =
        user?.userType === 'EMPLOYEE' ? '/employee/login' : '/customer/login';
      navigate(target, { replace: true });
    };

    const reset = () => {
      lastActivityRef.current = Date.now();
      if (timerRef.current) {
        clearTimeout(timerRef.current);
      }
      timerRef.current = setTimeout(doLogout, IDLE_MS);
    };

    const onVisibility = () => {
      if (
        document.visibilityState === 'visible' &&
        Date.now() - lastActivityRef.current >= IDLE_MS
      ) {
        doLogout();
      }
    };

    ACTIVITY_EVENTS.forEach((evt) =>
      window.addEventListener(evt, reset, { passive: true })
    );
    document.addEventListener('visibilitychange', onVisibility);
    reset();

    return () => {
      ACTIVITY_EVENTS.forEach((evt) => window.removeEventListener(evt, reset));
      document.removeEventListener('visibilitychange', onVisibility);
      if (timerRef.current) {
        clearTimeout(timerRef.current);
      }
    };
  }, [isAuthenticated, refreshToken, user, dispatch, navigate]);

  return null;
}
