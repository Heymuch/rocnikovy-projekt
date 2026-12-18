import { MatPaginatorHarness } from '@angular/material/paginator/testing';

import { ADMIN, CUSTOMER } from './support/fake-oidc';
import { confirmedOrder, order, orderDetail, ordersPage } from './support/fixtures';
import { setupIntegrationTests, startApp } from './support/test-app';

const SEARCH = '/api/orders/search';

describe('Přehled objednávek', () => {
  setupIntegrationTests();

  it('zákazník vidí své objednávky s doplněnými stanicemi, zbožím a časy', async () => {
    const app = await startApp('/order-overview', CUSTOMER);
    expect(app.page).toContain('Načítání dat…');

    const request = await app.respond(
      'GET',
      SEARCH,
      ordersPage([order(), confirmedOrder({ id: 'order-2', code: 'ORD-0002' })]),
    );

    expect(request.request.params.toString()).toBe('page=0&size=10');
    expect(request.request.headers.get('X-Include')).toBe('trainSet,cargoType,station');
    expect(app.table()).toEqual([
      {
        code: 'ORD-0001',
        name: 'Dřevo do Brna',
        status: 'Čeká ve frontě',
        cargoType: 'Dřevo',
        route: 'Praha-Libeň → Brno hl.n.',
        departure: '20. 12. 2026 8:00 preferovaný',
        arrival: '23. 12. 2026 18:30 preferovaný',
      },
      // Potvrzená objednávka ukazuje skutečné časy vlaku.
      expect.objectContaining({
        code: 'ORD-0002',
        status: 'Potvrzená',
        departure: '11. 12. 2026 6:00',
        arrival: '11. 12. 2026 20:00',
      }),
    ]);
  });

  it('administrátor si vyžádá i uživatele a vidí, komu objednávka patří', async () => {
    const app = await startApp('/order-overview', ADMIN);
    const request = await app.respond('GET', SEARCH, ordersPage([order()], { withUsers: true }));

    expect(request.request.headers.get('X-Include')).toBe('trainSet,cargoType,station,user');
    expect(app.table()[0]['user']).toBe('Harry Potter (harry.potter@example.com)');
  });

  it('prázdný přehled to oznámí', async () => {
    const app = await startApp('/order-overview', CUSTOMER);
    await app.respond('GET', SEARCH, ordersPage([]));

    expect(app.texts('.empty-state')).toEqual(['Nebyla nalezena žádná data.']);
  });

  it('stránkování načte další stránku a po návratu z detailu na ní zůstane', async () => {
    const app = await startApp('/order-overview', CUSTOMER);
    await app.respond('GET', SEARCH, ordersPage([order()], { totalCount: 12 }));

    const paginator = await app.loader.getHarness(MatPaginatorHarness);
    expect(await paginator.getRangeLabel()).toBe('1 – 10 z 12');

    await paginator.goToNextPage();
    const secondPage = ordersPage([order({ id: 'order-11', code: 'ORD-0011' })], {
      totalCount: 12,
      pageNumber: 1,
    });
    const next = await app.respond('GET', SEARCH, secondPage);
    expect(next.request.params.get('page')).toBe('1');
    expect(await paginator.getRangeLabel()).toBe('11 – 12 z 12');

    await app.click(app.get('tr.mat-mdc-row'));
    expect(app.url).toBe('/order-overview/order-11');
    await app.respond('GET', '/api/orders/order-11', orderDetail());

    await app.click('Zpět');
    const reloaded = await app.respond('GET', SEARCH, secondPage);
    expect(reloaded.request.params.get('page')).toBe('1');
    expect(app.table()[0]['code']).toBe('ORD-0011');
  });

  it('krátký výpadek spojení vyřeší tiché opakování požadavku', async () => {
    const app = await startApp('/order-overview', CUSTOMER);

    await app.dropConnection('GET', SEARCH);
    await app.respond('GET', SEARCH, ordersPage([order()]));

    expect(app.table()).toHaveLength(1);
    expect(app.hasMessage()).toBe(false);
  });

  it('trvalou chybu serveru ohlásí a nabídne nové načtení', async () => {
    const app = await startApp('/order-overview', CUSTOMER);

    await app.fail('GET', SEARCH, 500);
    await app.fail('GET', SEARCH, 500);

    expect(await app.message()).toBe('Server je momentálně nedostupný. Zkuste to prosím později.');
    expect(app.page).toContain('Nepodařilo se načíst data.');

    await app.click('Zkusit znovu');
    await app.respond('GET', SEARCH, ordersPage([order()]));
    expect(app.table()).toHaveLength(1);
  });

  it('po vypršení přihlášení nabídne nové a zapamatuje si stránku', async () => {
    const app = await startApp('/order-overview', CUSTOMER);

    await app.fail('GET', SEARCH, 401, 'Token is not valid or has expired.');
    expect(await app.message()).toBe('Vaše přihlášení vypršelo. Přihlaste se prosím znovu.');

    await app.click('Přihlásit se');
    expect(app.oidc.authorize).toHaveBeenCalledTimes(1);
    expect(sessionStorage.getItem('auth.returnUrl')).toBe('/order-overview');
  });

  it('zablokovanému uživateli vysvětlí, proč nic nevidí', async () => {
    const app = await startApp('/order-overview', CUSTOMER);

    await app.fail('GET', SEARCH, 403, 'Your account has been blocked.');

    const blocked = 'Váš účet byl zablokován. Pro odblokování kontaktujte administrátora.';
    expect(await app.message()).toBe(blocked);
    expect(app.page).toContain(blocked);
  });
});
