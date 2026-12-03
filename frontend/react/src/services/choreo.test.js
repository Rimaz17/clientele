import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const sdkClient = {
  initialize: vi.fn(),
  signIn: vi.fn(),
  getAccessToken: vi.fn(),
  clearSession: vi.fn(),
};

vi.mock('@thunderid/browser', () => ({
  // A regular function, so `new ThunderIDBrowserClient()` returns the fake.
  ThunderIDBrowserClient: vi.fn(function ThunderIDBrowserClient() {
    return sdkClient;
  }),
}));

// The module initialises the SDK once, so every test gets a fresh copy.
const loadModule = async () => {
  vi.resetModules();
  return import('./choreo.js');
};

describe('choreo service', () => {
  beforeEach(() => {
    vi.stubEnv('VITE_CHOREO_BASE_URL', 'https://abc123-iam.dp1.us.cloud.choreolabs.io');
    vi.stubEnv('VITE_CHOREO_CLIENT_ID', 'abc123');
    sdkClient.initialize.mockResolvedValue(true);
    sdkClient.signIn.mockResolvedValue(undefined);
    sdkClient.getAccessToken.mockResolvedValue('choreo-access-token');
  });

  afterEach(() => {
    vi.unstubAllEnvs();
    vi.clearAllMocks();
  });

  it('is enabled only when the base URL and client ID are both set', async () => {
    const { isChoreoEnabled } = await loadModule();
    expect(isChoreoEnabled()).toBe(true);

    vi.stubEnv('VITE_CHOREO_CLIENT_ID', '');
    expect(isChoreoEnabled()).toBe(false);
  });

  it('starts the code flow with PKCE against the environment and comes back to the callback page', async () => {
    const { redirectToChoreo, CHOREO_CALLBACK_PATH } = await loadModule();

    await redirectToChoreo();

    expect(sdkClient.initialize).toHaveBeenCalledWith(
      expect.objectContaining({
        baseUrl: 'https://abc123-iam.dp1.us.cloud.choreolabs.io',
        clientId: 'abc123',
        afterSignInUrl: `${window.location.origin}${CHOREO_CALLBACK_PATH}`,
        enablePKCE: true,
      }),
    );
    expect(sdkClient.signIn).toHaveBeenCalledTimes(1);
  });

  it('initialises the SDK only once', async () => {
    const { redirectToChoreo } = await loadModule();

    await redirectToChoreo();
    await redirectToChoreo();

    expect(sdkClient.initialize).toHaveBeenCalledTimes(1);
  });

  it('finishes sign-in, returns the access token and drops the SDK session', async () => {
    const { finishChoreoSignIn } = await loadModule();

    await expect(finishChoreoSignIn()).resolves.toBe('choreo-access-token');
    expect(sdkClient.signIn).toHaveBeenCalledTimes(1);
    expect(sdkClient.clearSession).toHaveBeenCalledTimes(1);
  });

  it('fails when Choreo returns no access token', async () => {
    sdkClient.getAccessToken.mockResolvedValue('');
    const { finishChoreoSignIn } = await loadModule();

    await expect(finishChoreoSignIn()).rejects.toThrow('Choreo did not return an access token.');
  });

  it('reads the error Choreo puts on the callback URL', async () => {
    const { getChoreoCallbackError } = await loadModule();

    expect(getChoreoCallbackError('?code=abc&state=xyz')).toBeNull();
    expect(
      getChoreoCallbackError(
        '?error=access_denied&error_description=User%20denied%20the%20consent',
      ),
    ).toBe('User denied the consent');
    expect(getChoreoCallbackError('?error=access_denied')).toBe('access_denied');
  });
});
