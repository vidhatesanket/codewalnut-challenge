import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { SearchHub } from './SearchHub';

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

describe('SearchHub sign-in and search flow', () => {
  it('shows a useful error when credentials are rejected', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ error: 'Invalid username or password' }), { status: 401 })));
    const user = userEvent.setup();
    render(<SearchHub />);
    await user.type(screen.getByLabelText('Username'), 'viewer');
    await user.type(screen.getByLabelText('Password'), 'wrong');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid username or password');
  });

  it('signs in, sends a bounded server page request, and formats USD prices', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response(JSON.stringify({ accessToken: 'test-token', role: 'VIEWER' }), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ items: [{ id: 'FIX-001', name: 'Alpha Drill', category: 'TOOLS', priceCents: 10000 }], page: 0, size: 20, total: 1, totalPages: 1 }), { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();
    render(<SearchHub />);
    await user.type(screen.getByLabelText('Username'), 'viewer');
    await user.type(screen.getByLabelText('Password'), 'secret');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findAllByText('Alpha Drill', {}, { timeout: 2000 })).toHaveLength(2);
    expect(screen.getAllByText('$100.00')).toHaveLength(2);
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
    expect(String(fetchMock.mock.calls[1][0])).toContain('size=20');
  });
});
