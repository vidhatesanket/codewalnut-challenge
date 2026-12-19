import { expect, test, type APIRequestContext } from '@playwright/test';

const adminCredentials = { username: 'admin', password: 'AdminDemo123!' };
const viewerCredentials = { username: 'viewer', password: 'ViewerDemo123!' };

async function tokenFor(request: APIRequestContext, credentials: typeof adminCredentials) {
  const response = await request.post('/api/auth/login', { data: credentials });
  expect(response.ok()).toBeTruthy();
  return (await response.json()).accessToken as string;
}

async function restoreDrill(request: APIRequestContext) {
  const token = await tokenFor(request, adminCredentials);
  await request.patch('/api/products/FIX-001/visibility', {
    headers: { Authorization: `Bearer ${token}` }, data: { active: true },
  });
}

test.afterEach(async ({ request }) => {
  await restoreDrill(request);
});

test('viewer can search active prefixes and page through exact server results', async ({ page }) => {
  await page.goto('/');
  await page.getByLabel('Username').fill(viewerCredentials.username);
  await page.getByLabel('Password').fill(viewerCredentials.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'SearchHub Catalog' })).toBeVisible();

  await page.getByLabel('Name prefix').fill(' ALPHA ');
  await page.getByLabel('Category').selectOption('TOOLS');
  await expect(page.getByText('3', { exact: true })).toBeVisible();
  await expect(page.getByText('FIX-001').first()).toBeVisible();
  await expect(page.getByText('FIX-002').first()).toBeVisible();
  await expect(page.getByText('FIX-004')).toHaveCount(0);
  await page.getByRole('button', { name: 'Next' }).click();
  await expect(page.getByText('FIX-003').first()).toBeVisible();
  await expect(page.getByText('FIX-001')).toHaveCount(0);
});

test('invalid credentials are shown and rapidly changed searches keep the latest response', async ({ page }) => {
  await page.goto('/');
  await page.getByLabel('Username').fill(viewerCredentials.username);
  await page.getByLabel('Password').fill('incorrect');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('alert')).toContainText('Invalid username or password');

  let delayedStarted!: () => void;
  const delayedRequest = new Promise<void>((resolve) => { delayedStarted = resolve; });
  await page.route('**/api/products/search*', async (route) => {
    const query = new URL(route.request().url()).searchParams.get('q') ?? '';
    if (query === 'a') {
      delayedStarted();
      await new Promise((resolve) => setTimeout(resolve, 700));
      try {
        await route.fulfill({ json: { items: [{ id: 'STALE-1', name: 'Stale Device', category: 'TOOLS', priceCents: 100 }], page: 0, size: 20, total: 1, totalPages: 1 } });
      } catch { /* The browser may already have aborted this superseded request. */ }
      return;
    }
    const items = query === 'alpha' ? [{ id: 'LATEST-1', name: 'Alpha Current', category: 'TOOLS', priceCents: 1234 }] : [];
    await route.fulfill({ json: { items, page: 0, size: 20, total: items.length, totalPages: items.length ? 1 : 0 } });
  });

  await page.getByLabel('Username').fill(viewerCredentials.username);
  await page.getByLabel('Password').fill(viewerCredentials.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'SearchHub Catalog' })).toBeVisible();
  await page.getByLabel('Name prefix').fill('a');
  await delayedRequest;
  await page.getByLabel('Name prefix').fill('alpha');
  await expect(page.getByText('Alpha Current').first()).toBeVisible();
  await page.waitForTimeout(800);
  await expect(page.getByText('Stale Device')).toHaveCount(0);
});

test('admin can hide a product while viewers have no visibility control', async ({ page, request }) => {
  await restoreDrill(request);
  await page.goto('/');
  await page.getByLabel('Username').fill(adminCredentials.username);
  await page.getByLabel('Password').fill(adminCredentials.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await page.getByLabel('Name prefix').fill('alpha');
  await page.getByLabel('Category').selectOption('TOOLS');
  const hideButton = page.getByRole('button', { name: 'Hide Alpha Drill' }).first();
  await hideButton.waitFor({ state: 'visible' });
  await hideButton.click();
  await expect(page.getByText('2', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Sign out' }).click();
  await page.getByLabel('Username').fill(viewerCredentials.username);
  await page.getByLabel('Password').fill(viewerCredentials.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await page.getByLabel('Name prefix').fill('alpha');
  await page.getByLabel('Category').selectOption('TOOLS');
  await expect(page.getByRole('button', { name: /Hide/ })).toHaveCount(0);
  await expect(page.getByText('FIX-001')).toHaveCount(0);
});

test('sign-out prevents an in-flight response from crossing into the next session', async ({ page }) => {
  let firstSearchStarted!: () => void;
  const firstSearch = new Promise<void>((resolve) => { firstSearchStarted = resolve; });
  let alphaRequests = 0;
  await page.route('**/api/products/search*', async (route) => {
    const query = new URL(route.request().url()).searchParams.get('q') ?? '';
    if (query === 'alpha' && alphaRequests++ === 0) {
      firstSearchStarted();
      await new Promise((resolve) => setTimeout(resolve, 700));
      try {
        await route.fulfill({ json: { items: [{ id: 'OLD-SESSION', name: 'Old Session Product', category: 'TOOLS', priceCents: 100 }], page: 0, size: 20, total: 1, totalPages: 1 } });
      } catch { /* Expected if sign-out aborts the previous request. */ }
      return;
    }
    const items = query === 'alpha' ? [{ id: 'NEW-SESSION', name: 'New Session Product', category: 'TOOLS', priceCents: 200 }] : [];
    await route.fulfill({ json: { items, page: 0, size: 20, total: items.length, totalPages: items.length ? 1 : 0 } });
  });

  await page.goto('/');
  await page.getByLabel('Username').fill(viewerCredentials.username);
  await page.getByLabel('Password').fill(viewerCredentials.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await page.getByLabel('Name prefix').fill('alpha');
  await firstSearch;
  await page.getByRole('button', { name: 'Sign out' }).click();
  await page.getByLabel('Username').fill(viewerCredentials.username);
  await page.getByLabel('Password').fill(viewerCredentials.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByText('New Session Product').first()).toBeVisible();
  await page.waitForTimeout(800);
  await expect(page.getByText('Old Session Product')).toHaveCount(0);
});
