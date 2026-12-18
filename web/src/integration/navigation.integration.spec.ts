import { ADMIN, CUSTOMER } from './support/fake-oidc';
import { order, ordersPage } from './support/fixtures';
import { setupIntegrationTests, startApp } from './support/test-app';

describe('Navigace, přihlášení a jazyk', () => {
  setupIntegrationTests();

  it('nepřihlášený vidí úvodní stránku a v menu jen přihlášení', async () => {
    const app = await startApp('/', null);

    expect(app.page).toContain('Nákladní železniční doprava');
    expect(app.buttons('Přehled objednávek')).toHaveLength(0);
    expect(app.buttons('Odhlásit se')).toHaveLength(0);

    await app.click('Přihlásit se');
    expect(app.oidc.authorize).toHaveBeenCalledWith(undefined, {
      customParams: { ui_locales: 'cs' },
    });
  });

  it('nepřihlášeného pošle z chráněné stránky na Keycloak a zapamatuje si cíl', async () => {
    const app = await startApp('/order-overview/order-1', null);

    expect(app.oidc.authorize).toHaveBeenCalledTimes(1);
    expect(sessionStorage.getItem('auth.returnUrl')).toBe('/order-overview/order-1');
    expect(app.all('app-order-detail')).toHaveLength(0);
  });

  it('po návratu z Keycloaku obnoví původní adresu', async () => {
    const originalUrl = window.location.href;
    sessionStorage.setItem('auth.returnUrl', '/order-overview/order-1');

    try {
      await startApp('/', CUSTOMER);

      expect(window.location.pathname).toBe('/order-overview/order-1');
      expect(sessionStorage.getItem('auth.returnUrl')).toBeNull();
    } finally {
      window.history.replaceState(null, '', originalUrl);
    }
  });

  it.each([
    {
      user: CUSTOMER,
      visible: ['Přehled objednávek', 'Nová objednávka'],
      hidden: ['Přehled vlaků', 'Přehled uživatelů'],
    },
    {
      user: ADMIN,
      visible: ['Přehled objednávek', 'Přehled vlaků', 'Přehled uživatelů'],
      hidden: ['Nová objednávka'],
    },
  ])('menu odpovídá roli uživatele $user.name', async ({ user, visible, hidden }) => {
    const app = await startApp('/', user);

    visible.forEach((name) => expect(app.buttons(name), name).toHaveLength(1));
    hidden.forEach((name) => expect(app.buttons(name), name).toHaveLength(0));
    expect(app.texts('.user__name')).toEqual([user.name]);
  });

  it.each([
    { user: CUSTOMER, url: '/users' },
    { user: CUSTOMER, url: '/train-overview' },
    { user: CUSTOMER, url: '/train-overview/train-1' },
    { user: ADMIN, url: '/new-order' },
    { user: ADMIN, url: '/neexistuje' },
  ])('$user.name se z $url dostane na úvodní stránku', async ({ user, url }) => {
    const app = await startApp(url, user);

    // Že stránka nestihla nic načíst, ověří kontrola nevyřízených požadavků po testu.
    expect(app.url).toBe('/');
    expect(app.page).toContain('Nákladní železniční doprava');
  });

  it('odhlášení předá Keycloaku', async () => {
    const app = await startApp('/', CUSTOMER);

    await app.click('Odhlásit se');

    expect(app.oidc.logoff).toHaveBeenCalledTimes(1);
  });

  it('přepnutí jazyka přeloží otevřenou stránku včetně dat a stránkování', async () => {
    const app = await startApp('/order-overview', CUSTOMER);
    await app.respond('GET', '/api/orders/search', ordersPage([order()]));

    expect(app.table()[0]).toMatchObject({
      status: 'Čeká ve frontě',
      departure: '20. 12. 2026 8:00 preferovaný',
    });

    await app.click('Přepnout jazyk na angličtina');
    await app.loadTranslations();

    expect(app.table()[0]).toMatchObject({ status: 'In queue', cargoType: 'Wood' });
    expect(app.table()[0]['departure']).toContain('20 Dec 2026, 08:00');
    expect(app.texts('.mat-mdc-paginator-range-label')).toEqual(['1 – 1 of 1']);
    expect(document.documentElement.lang).toBe('en');
    expect(localStorage.getItem('feicargo.language')).toBe('en');
  });
});
