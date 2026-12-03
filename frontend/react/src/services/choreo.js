// Where Choreo sends the browser back after sign-in. It must be listed under
// the application's Authorized redirect URIs in the Choreo console.
export const CHOREO_CALLBACK_PATH = '/auth/choreo/callback';

// baseUrl is the environment's data plane URL in Choreo Identity & Access
// Management, where users sign in and tokens are issued.
const settings = () => ({
  baseUrl: import.meta.env.VITE_CHOREO_BASE_URL,
  clientId: import.meta.env.VITE_CHOREO_CLIENT_ID,
});

// The button and the callback page appear only when both values are set.
export const isChoreoEnabled = () => {
  const { baseUrl, clientId } = settings();
  return Boolean(baseUrl && clientId);
};

let clientPromise;

// One SDK client for the whole app, created on first use. The SDK is loaded
// only then, so the sign-in page stays small and makes no requests to
// Choreo until someone chooses it.
const getClient = () => {
  clientPromise ??= createClient();
  return clientPromise;
};

const createClient = async () => {
  const { baseUrl, clientId } = settings();
  const { ThunderIDBrowserClient } = await import('@thunderid/browser');
  const client = new ThunderIDBrowserClient();
  await client.initialize({
    baseUrl,
    clientId,
    afterSignInUrl: `${window.location.origin}${CHOREO_CALLBACK_PATH}`,
    scopes: ['openid', 'email', 'roles'],
    // Authorization Code flow with PKCE: a public client has no secret, so
    // the code is bound to a one-time verifier kept in this browser tab.
    enablePKCE: true,
    storage: 'sessionStorage',
  });
  return client;
};

// Leaves the app for the Choreo sign-in page.
export const redirectToChoreo = async () => {
  const client = await getClient();
  await client.signIn();
};

/**
 * Runs on the callback page: swaps the authorization code in the URL for
 * Choreo tokens and returns the access token. The SDK session is cleared
 * afterwards, because the app keeps only its own Clientele token.
 */
export const finishChoreoSignIn = async () => {
  const client = await getClient();
  await client.signIn();
  const accessToken = await client.getAccessToken();
  client.clearSession();
  if (!accessToken) {
    throw new Error('Choreo did not return an access token.');
  }
  return accessToken;
};

/**
 * Choreo reports a failed or cancelled sign-in, such as a declined consent,
 * as `error` and `error_description` query parameters on the callback URL.
 */
export const getChoreoCallbackError = (search) => {
  const params = new URLSearchParams(search);
  if (!params.has('error')) {
    return null;
  }
  return params.get('error_description') || params.get('error');
};
