import { Link, Spinner, Stack, Text } from '@chakra-ui/react';
import { useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext.jsx';
import { getApiErrorMessage } from '../../services/apiErrors.js';
import {
  finishChoreoSignIn,
  getChoreoCallbackError,
  isChoreoEnabled,
} from '../../services/choreo.js';
import AuthLayout from '../shared/AuthLayout.jsx';

const NOT_ENABLED_MESSAGE = 'Sign-in with Choreo is not set up for this app.';

/**
 * The page Choreo sends the browser back to. It finishes the Choreo
 * sign-in, trades the Choreo access token for a Clientele token and opens
 * the customer list. On failure it says why and links back to the sign-in page.
 */
const ChoreoCallback = () => {
  const { loginWithChoreo } = useAuth();
  const navigate = useNavigate();
  const { search } = useLocation();
  const [error, setError] = useState(null);
  // An authorization code works only once, and StrictMode runs effects twice
  // in development, so the exchange must not start a second time.
  const started = useRef(false);

  useEffect(() => {
    if (started.current) {
      return;
    }
    started.current = true;

    if (!isChoreoEnabled()) {
      setError(NOT_ENABLED_MESSAGE);
      return;
    }
    const choreoError = getChoreoCallbackError(search);
    if (choreoError) {
      setError(choreoError);
      return;
    }
    finishChoreoSignIn()
      .then(loginWithChoreo)
      .then(() => navigate('/dashboard/customers', { replace: true }))
      .catch((err) => setError(getApiErrorMessage(err, err?.message)));
  }, [search, loginWithChoreo, navigate]);

  if (error) {
    return (
      <AuthLayout
        title="Sign-in with Choreo failed"
        footer={
          <Link color="brand.blueDark" href="/">
            Back to sign in
          </Link>
        }
      >
        <Text role="alert">{error}</Text>
      </AuthLayout>
    );
  }

  return (
    <AuthLayout title="Signing you in">
      <Stack direction="row" spacing={3} alignItems="center">
        <Spinner size="sm" color="blue.500" />
        <Text>Finishing sign-in with Choreo…</Text>
      </Stack>
    </AuthLayout>
  );
};

export default ChoreoCallback;
