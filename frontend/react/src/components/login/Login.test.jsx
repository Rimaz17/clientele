import { ChakraProvider } from '@chakra-ui/react';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import AuthProvider from '../context/AuthContext.jsx';
import Login from './Login.jsx';
import { isChoreoEnabled, redirectToChoreo } from '../../services/choreo.js';

vi.mock('../../services/choreo.js', () => ({
  isChoreoEnabled: vi.fn(() => false),
  redirectToChoreo: vi.fn(),
}));

const renderLogin = () =>
  render(
    <ChakraProvider>
      <AuthProvider>
        <MemoryRouter>
          <Login />
        </MemoryRouter>
      </AuthProvider>
    </ChakraProvider>,
  );

describe('Login', () => {
  afterEach(() => {
    vi.clearAllMocks();
  });

  it('renders the sign-in form', () => {
    renderLogin();

    expect(screen.getByRole('heading', { name: 'Sign in to your account' })).toBeInTheDocument();
    expect(screen.getByText('Email')).toBeInTheDocument();
    expect(screen.getByPlaceholderText('Type your password')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeInTheDocument();
  });

  it('keeps the login button disabled until the form is valid', async () => {
    renderLogin();

    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeDisabled();
  });

  it('hides Sign in with Choreo when Choreo is not set up', () => {
    renderLogin();

    expect(screen.queryByRole('button', { name: 'Sign in with Choreo' })).not.toBeInTheDocument();
  });

  it('sends the user to Choreo from the Sign in with Choreo button', async () => {
    isChoreoEnabled.mockReturnValue(true);
    redirectToChoreo.mockReturnValue(new Promise(() => {}));
    renderLogin();

    await userEvent.click(screen.getByRole('button', { name: 'Sign in with Choreo' }));

    expect(redirectToChoreo).toHaveBeenCalledTimes(1);
    expect(screen.getByRole('button', { name: /Opening Choreo/ })).toBeDisabled();
  });
});
