import { FormEvent, useEffect, useRef, useState } from 'react';

type Session = { accessToken: string; role: string };
type Product = { id: string; name: string; category: string; priceCents: number };
type ProductPage = { items: Product[]; page: number; size: number; total: number; totalPages: number };

const currency = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' });

async function api<T>(url: string, token: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, {
    ...init,
    headers: { Authorization: `Bearer ${token}`, ...(init?.body ? { 'Content-Type': 'application/json' } : {}), ...init?.headers },
  });
  if (!response.ok) {
    if (response.status === 401) throw Object.assign(new Error('Your session expired. Please sign in again.'), { status: 401 });
    const payload = await response.json().catch(() => null) as { error?: string } | null;
    throw Object.assign(new Error(payload?.error || `Request failed (${response.status})`), { status: response.status });
  }
  if (response.status === 204) return undefined as T;
  return response.json() as Promise<T>;
}

export function SearchHub() {
  const [session, setSession] = useState<Session | null>(null);
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [loginBusy, setLoginBusy] = useState(false);
  const [query, setQuery] = useState('');
  const [category, setCategory] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState<ProductPage | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [hidingId, setHidingId] = useState('');
  const [refreshVersion, setRefreshVersion] = useState(0);
  const requestId = useRef(0);

  function signOut(message = '') {
    requestId.current += 1;
    setSession(null);
    setResult(null);
    setLoading(false);
    setError(message);
    setPassword('');
    setPage(0);
  }

  async function signIn(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setLoginBusy(true);
    setError('');
    try {
      const response = await fetch('/api/auth/login', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password }),
      });
      const payload = await response.json().catch(() => null) as { accessToken?: string; role?: string; error?: string } | null;
      if (!response.ok || !payload?.accessToken || !payload.role) throw new Error(payload?.error || 'Unable to sign in. Check your credentials.');
      setSession({ accessToken: payload.accessToken, role: payload.role });
      setPassword(''); setError(''); setPage(0);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Unable to sign in. Please try again.');
    } finally { setLoginBusy(false); }
  }

  useEffect(() => {
    if (!session) return;
    const controller = new AbortController();
    const currentRequest = ++requestId.current;
    setLoading(true);
    setError('');
    const timer = window.setTimeout(async () => {
      const params = new URLSearchParams({ q: query, page: String(page), size: '20' });
      if (category) params.set('category', category);
      try {
        const response = await fetch(`/api/products/search?${params}`, {
          signal: controller.signal,
          headers: { Authorization: `Bearer ${session.accessToken}` },
        });
        if (response.status === 401) {
          if (currentRequest === requestId.current) signOut('Your session expired. Please sign in again.');
          return;
        }
        if (!response.ok) {
          const payload = await response.json().catch(() => null) as { error?: string } | null;
          throw new Error(payload?.error || `Search failed (${response.status})`);
        }
        const data = await response.json() as ProductPage;
        if (currentRequest === requestId.current) setResult(data);
      } catch (reason) {
        if (controller.signal.aborted || currentRequest !== requestId.current) return;
        setError(reason instanceof Error ? reason.message : 'Search failed. Please try again.');
        setResult(null);
      } finally {
        if (currentRequest === requestId.current) setLoading(false);
      }
    }, 300);
    return () => { window.clearTimeout(timer); controller.abort(); };
  }, [session, query, category, page, refreshVersion]);

  async function hide(product: Product) {
    if (!session) return;
    setHidingId(product.id); setError('');
    try {
      await api<void>(`/api/products/${encodeURIComponent(product.id)}/visibility`, session.accessToken, {
        method: 'PATCH', body: JSON.stringify({ active: false }),
      });
      setPage(0);
      setRefreshVersion((version) => version + 1);
    } catch (reason) {
      if ((reason as { status?: number })?.status === 401) signOut('Your session expired. Please sign in again.');
      else setError(reason instanceof Error ? reason.message : 'Could not hide this product.');
    } finally { setHidingId(''); }
  }

  if (!session) {
    return <main className="app-shell sign-in-shell">
      <section className="signin-card card border-0 shadow-lg" aria-labelledby="signin-title">
        <div className="brand-mark" aria-hidden="true">S</div>
        <p className="eyebrow mb-2">INVENTORY WORKSPACE</p>
        <h1 id="signin-title" className="h3 mb-2">Welcome to SearchHub</h1>
        <p className="text-secondary mb-4">Sign in to search the product catalog.</p>
        {error && <div className="alert alert-danger" role="alert">{error}</div>}
        <form onSubmit={signIn}>
          <div className="mb-3">
            <label className="form-label" htmlFor="username">Username</label>
            <input id="username" className="form-control form-control-lg" autoComplete="username" value={username} onChange={(event) => setUsername(event.target.value)} required disabled={loginBusy} />
          </div>
          <div className="mb-4">
            <label className="form-label" htmlFor="password">Password</label>
            <input id="password" type="password" className="form-control form-control-lg" autoComplete="current-password" value={password} onChange={(event) => setPassword(event.target.value)} required disabled={loginBusy} />
          </div>
          <button className="btn btn-primary btn-lg w-100" type="submit" disabled={loginBusy}>
            {loginBusy && <span className="spinner-border spinner-border-sm me-2" aria-hidden="true" />}
            {loginBusy ? 'Signing in…' : 'Sign in'}
          </button>
        </form>
      </section>
    </main>;
  }

  return <main className="app-shell catalog-shell">
    <header className="topbar">
      <div className="container-fluid content-width d-flex align-items-center justify-content-between gap-3">
        <div className="d-flex align-items-center gap-3">
          <div className="brand-mark brand-small" aria-hidden="true">S</div>
          <div><p className="eyebrow mb-0">INVENTORY WORKSPACE</p><h1 className="h5 mb-0">SearchHub Catalog</h1></div>
        </div>
        <button className="btn btn-outline-secondary" type="button" onClick={() => signOut()}>Sign out</button>
      </div>
    </header>
    <section className="container-fluid content-width py-4 py-lg-5">
      <div className="d-flex flex-wrap justify-content-between align-items-end gap-3 mb-4">
        <div><p className="eyebrow mb-2">PRODUCT DIRECTORY</p><h2 className="display-6 fw-semibold mb-1">Find what you need.</h2><p className="text-secondary mb-0">Search active products by name prefix and category.</p></div>
        {result && <div className="total-badge" aria-live="polite"><strong>{result.total.toLocaleString()}</strong><span>active matches</span></div>}
      </div>
      <section className="filter-card card border-0 shadow-sm mb-4" aria-label="Catalog search filters">
        <div className="card-body p-3 p-md-4"><div className="row g-3 align-items-end">
          <div className="col-12 col-md-8">
            <label className="form-label fw-semibold" htmlFor="search-query">Name prefix</label>
            <div className="input-group input-group-lg"><span className="input-group-text" aria-hidden="true">⌕</span><input id="search-query" className="form-control" type="search" value={query} onChange={(event) => { setQuery(event.target.value); setPage(0); }} placeholder="Try alpha or A+B" maxLength={80} /><button className="btn btn-outline-secondary" type="button" aria-label="Clear search" onClick={() => { setQuery(''); setPage(0); }} disabled={!query}>Clear</button></div>
            <div className="form-text">Literal prefix matching · up to 80 characters</div>
          </div>
          <div className="col-12 col-md-4">
            <label className="form-label fw-semibold" htmlFor="category">Category</label>
            <select id="category" className="form-select form-select-lg" value={category} onChange={(event) => { setCategory(event.target.value); setPage(0); }}>
              <option value="">All categories</option><option value="TOOLS">Tools</option><option value="OFFICE">Office</option><option value="ELECTRONICS">Electronics</option>
            </select>
          </div>
        </div></div>
      </section>
      {error && <div className="alert alert-danger" role="alert">{error}{error.includes('session') && <button className="btn btn-sm btn-outline-danger ms-3" onClick={() => signOut(error)}>Sign in</button>}</div>}
      <section className="results-card card border-0 shadow-sm" aria-label="Search results" aria-busy={loading}>
        {loading && <div className="loading-line" aria-label="Loading results" />}
        {loading && !result ? <div className="empty-state"><span className="spinner-border text-primary" role="status"><span className="visually-hidden">Loading products…</span></span><p className="mt-3 mb-0">Searching the catalog…</p></div> : result?.items.length ? <>
          <div className="table-responsive d-none d-md-block"><table className="table align-middle mb-0"><thead><tr><th scope="col">Product</th><th scope="col">Category</th><th scope="col" className="text-end">Price</th>{session.role === 'ADMIN' && <th scope="col" className="text-end">Action</th>}</tr></thead>
            <tbody>{result.items.map((item) => <tr key={item.id}><td><div className="product-name">{item.name}</div><div className="product-id">{item.id}</div></td><td><span className="category-pill">{item.category}</span></td><td className="text-end price">{currency.format(item.priceCents / 100)}</td>{session.role === 'ADMIN' && <td className="text-end"><button className="btn btn-sm btn-outline-danger" onClick={() => void hide(item)} disabled={hidingId === item.id} aria-label={`Hide ${item.name}`}>
              {hidingId === item.id ? 'Hiding…' : 'Hide'}
            </button></td>}</tr>)}</tbody>
          </table></div>
          <div className="mobile-results d-md-none">{result.items.map((item) => <article className="mobile-product" key={item.id}><div className="d-flex justify-content-between gap-3"><div><h3 className="h6 mb-1">{item.name}</h3><div className="product-id">{item.id}</div></div><strong className="price text-nowrap">{currency.format(item.priceCents / 100)}</strong></div><div className="d-flex justify-content-between align-items-center mt-3"><span className="category-pill">{item.category}</span>{session.role === 'ADMIN' && <button className="btn btn-sm btn-outline-danger" onClick={() => void hide(item)} disabled={hidingId === item.id}>Hide</button>}</div></article>)}</div>
          <footer className="pagination-bar d-flex align-items-center justify-content-between gap-3"><span className="small text-secondary">Page {result.page + 1} of {Math.max(result.totalPages, 1)}</span><nav aria-label="Result pages" className="d-flex gap-2"><button className="btn btn-outline-secondary" onClick={() => setPage((current) => Math.max(0, current - 1))} disabled={page === 0 || loading}>Previous</button><button className="btn btn-primary" onClick={() => setPage((current) => current + 1)} disabled={page + 1 >= result.totalPages || loading}>Next</button></nav></footer>
        </> : !loading && !error ? <div className="empty-state"><div className="empty-icon" aria-hidden="true">⌕</div><h3 className="h5">No products found</h3><p className="text-secondary mb-0">Try a different name prefix or category.</p></div> : null}
      </section>
      <p className="footer-note">Results are matched against active catalog items.</p>
    </section>
  </main>;
}
