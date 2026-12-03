import { ChakraProvider } from '@chakra-ui/react';
import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { fakeToken } from '../../test/fakeToken.js';
import AuthProvider from '../context/AuthContext.jsx';
import ChoreoCallback from './ChoreoCallback.jsx';
import { finishChoreoSignIn, isChoreoEnabled } from '../../services/choreo.js';
import { signInWithChoreo } from '../../services/client.js';

vi.mock('../../services/choreo.js', async (importOriginal) => ({
  ...(await importOriginal()),
  isChoreoEnabled: vi.fn(),
  finishChoreoSignIn: vi.fn(),
}));

vi.mock('../../services/client.js', () => ({
  login: vi.fn(),
  signInWithChoreo: vi.fn(),
}));

const renderCallback = (search = '?code=abc&state=xyz') =>
  render(
    <ChakraProvider>
      <AuthProvider>
        <MemoryRouter initialEntries={[`/auth/choreo/callback${search}`]}>
          <Routes>
            <Route path="/auth/choreo/callback" element={<ChoreoCallback />} />
            <Route path="/dashboard/customers" element={<p>Customer list</p>} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>
    </ChakraProvider>,
  );

describe('ChoreoCallback', () => {
  beforeEach(() => {
    isChoreoEnabled.mockReturnValue(true);
  });

  afterEach(() => {
    localStorage.clear();
    vi.clearAllMocks();
  });

  it('trades the Choreo token for a Clientele token and opens the customer list', async () => {
    const clienteleToken = fakeToken({ sub: 'alex@clientele.dev' });
    finishChoreoSignIn.mockResolvedValue('choreo-access-token');
    signInWithChoreo.mockResolvedValue({ headers: { authorization: clienteleToken } });

    renderCallback();

    expect(screen.getByText('Finishing sign-in with Choreo…')).toBeInTheDocument();
    expect(await screen.findByText('Customer list')).toBeInTheDocument();
    expect(signInWithChoreo).toHaveBeenCalledWith('choreo-access-token');
    expect(finishChoreoSignIn).toHaveBeenCalledTimes(1);
    expect(localStorage.getItem('access_token')).toBe(clienteleToken);
  });

  it('shows the message from the API when it refuses the sign-in', async () => {
    finishChoreoSignIn.mockResolvedValue('choreo-access-token');
    signInWithChoreo.mockRejectedValue({
      response: {
        status: 404,
        data: {
          message: 'No Clientele account uses this email. Sign up first, then sign in with Choreo',
        },
      },
    });

    renderCallback();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'No Clientele account uses this email',
    );
    expect(screen.getByRole('heading', { name: 'Sign-in with Choreo failed' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Back to sign in' })).toHaveAttribute('href', '/');
    expect(localStorage.getItem('access_token')).toBeNull();
  });

  it('shows the error Choreo sent back without calling the API', async () => {
    renderCallback('?error=access_denied&error_description=User%20denied%20the%20consent');

    expect(await screen.findByRole('alert')).toHaveTextContent('User denied the consent');
    expect(finishChoreoSignIn).not.toHaveBeenCalled();
    expect(signInWithChoreo).not.toHaveBeenCalled();
  });

  it('explains when Choreo is not set up', async () => {
    isChoreoEnabled.mockReturnValue(false);

    renderCallback();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Sign-in with Choreo is not set up for this app.',
    );
    expect(finishChoreoSignIn).not.toHaveBeenCalled();
  });
});
