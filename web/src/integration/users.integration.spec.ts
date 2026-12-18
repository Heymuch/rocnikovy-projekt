import { ADMIN, CUSTOMER } from './support/fake-oidc';
import { userOverview, usersPage } from './support/fixtures';
import { setupIntegrationTests, startApp, TestApp } from './support/test-app';

const SEARCH = '/api/users/search';
const blockUrl = (id: string) => `/api/users/${id}/block`;

const RON = userOverview({
  id: 'user-ron',
  name: 'Ron Weasley',
  email: 'ron.weasley@example.com',
  isBlocked: true,
  ordersCount: 0,
  totalSpent: 0,
  lastActivityAt: null,
});

async function openUsers(): Promise<TestApp> {
  const app = await startApp('/users', ADMIN);
  await app.respond('GET', SEARCH, usersPage([userOverview(), RON]));
  return app;
}

describe('Uživatelé', () => {
  setupIntegrationTests();

  it('přehled ukazuje útratu, aktivitu a stav blokace', async () => {
    const app = await startApp('/users', ADMIN);
    const request = await app.respond('GET', SEARCH, usersPage([userOverview(), RON]));

    expect(request.request.params.toString()).toBe('page=0&size=25');
    expect(app.table()).toEqual([
      {
        name: 'Harry Potter',
        email: 'harry.potter@example.com',
        ordersCount: '4',
        totalSpent: '250 000 Kč',
        lastActivityAt: '30. 11. 2026 15:45',
        status: 'Aktivní',
        actions: 'Blokovat',
      },
      expect.objectContaining({
        name: 'Ron Weasley',
        lastActivityAt: '—',
        status: 'Blokován',
        actions: 'Odblokovat',
      }),
    ]);
  });

  it('zablokování se po potvrzení serverem projeví v řádku bez nového načtení', async () => {
    const app = await openUsers();

    await app.click('Blokovat: Harry Potter');
    expect(app.button('Blokovat: Harry Potter').disabled).toBe(true);
    expect(app.table()[0]['status']).toBe('Aktivní');

    const request = await app.respond('PATCH', blockUrl(CUSTOMER.id), null);

    expect(request.request.body).toEqual({ isBlocked: true });
    expect(app.table()[0]).toMatchObject({ status: 'Blokován', actions: 'Odblokovat' });
    expect(await app.message()).toBe('Uživatel byl zablokován.');
  });

  it('dva uživatele lze měnit souběžně a výsledky se nepomíchají', async () => {
    const app = await openUsers();

    await app.click('Blokovat: Harry Potter');
    await app.click('Odblokovat: Ron Weasley');

    const ron = await app.respond('PATCH', blockUrl(RON.id), null);
    expect(ron.request.body).toEqual({ isBlocked: false });
    expect(app.table().map((row) => row['status'])).toEqual(['Aktivní', 'Aktivní']);
    expect(app.button('Blokovat: Harry Potter').disabled).toBe(true);

    await app.respond('PATCH', blockUrl(CUSTOMER.id), null);
    expect(app.table().map((row) => row['status'])).toEqual(['Blokován', 'Aktivní']);
  });

  it.each([
    { status: 400, message: 'Vlastní účet nemůžete zablokovat.' },
    { status: 404, message: 'Uživatel nebyl nalezen.' },
    { status: 502, message: 'Server je momentálně nedostupný. Zkuste to prosím později.' },
  ])('při chybě $status zůstane stav beze změny', async ({ status, message }) => {
    const app = await openUsers();

    await app.click('Blokovat: Harry Potter');
    await app.fail('PATCH', blockUrl(CUSTOMER.id), status);

    expect(await app.message()).toBe(message);
    expect(app.table()[0]['status']).toBe('Aktivní');
    expect(app.button('Blokovat: Harry Potter').disabled).toBe(false);
  });
});
