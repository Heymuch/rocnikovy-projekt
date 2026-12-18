import { ADMIN } from './support/fake-oidc';
import { iso, orderDetail, trainSet, trainSetDetail, trainSetsPage } from './support/fixtures';
import { setupIntegrationTests, startApp } from './support/test-app';

const SEARCH = '/api/train-sets/search';
const ASSEMBLE = '/api/train-sets/assemble';
const ASSEMBLE_BUTTON = 'Aktualizovat spojení vlaků';

describe('Vlaky', () => {
  setupIntegrationTests();

  it('přehled ukazuje trasu, časy a stav podle data odjezdu', async () => {
    const app = await startApp('/train-overview', ADMIN);
    const request = await app.respond(
      'GET',
      SEARCH,
      trainSetsPage([trainSet(), trainSet({ id: 'train-2', departureDate: iso(2026, 11, 30, 6) })]),
    );

    expect(request.request.headers.get('X-Include')).toBe('station');
    expect(app.table()).toEqual([
      {
        code: 'TRAIN-2026-ABC123',
        status: 'Plánovaný',
        route: 'Praha-Libeň → Brno hl.n.',
        departureDate: '11. 12. 2026 6:00',
        arrivalDate: '11. 12. 2026 20:00',
        expirationDate: '10. 12. 2026 6:00',
      },
      expect.objectContaining({ status: 'Odjetý' }),
    ]);
  });

  it('z přehledu vede cesta přes detail vlaku až na jeho objednávku', async () => {
    const app = await startApp('/train-overview', ADMIN);
    await app.respond('GET', SEARCH, trainSetsPage([trainSet()]));

    await app.click(app.get('tr.mat-mdc-row'));
    expect(app.url).toBe('/train-overview/train-1');
    const detail = await app.respond('GET', '/api/train-sets/train-1', trainSetDetail());

    expect(detail.request.headers.get('X-Include')).toBe(
      'locomotive,wagon,station,cargoType,railwayNode',
    );
    expect(app.value('Typ lokomotivy')).toBe('Vectron');
    expect(app.value('Typ vagónů')).toBe('Eas-u');
    expect(app.value('Celková cena')).toBe('98 000 Kč');
    expect(app.texts('.leaflet-tooltip')).toEqual(['Praha-Libeň', 'Brno hl.n.']);
    expect(app.table()).toEqual([
      expect.objectContaining({ code: 'ORD-0001', departure: '11. 12. 2026 6:00' }),
    ]);

    await app.click(app.get('tr.mat-mdc-row'));
    expect(app.url).toBe('/order-overview/order-1');
    await app.respond('GET', '/api/orders/order-1', orderDetail());
  });

  it('neexistující vlak ohlásí a vrátí na přehled', async () => {
    const app = await startApp('/train-overview/train-1', ADMIN);
    await app.fail('GET', '/api/train-sets/train-1', 404);
    expect(app.page).toContain('Vlak neexistuje.');

    await app.click('Zpět');
    expect(app.url).toBe('/train-overview');
    await app.respond('GET', SEARCH, trainSetsPage([]));
  });

  it('sestavení vlaků zablokuje tlačítko, ukáže souhrn a načte nové vlaky', async () => {
    const app = await startApp('/train-overview', ADMIN);
    await app.respond('GET', SEARCH, trainSetsPage([]));

    await app.click(ASSEMBLE_BUTTON);
    expect(app.button('Sestavuji vlaky…').disabled).toBe(true);

    await app.respond('POST', ASSEMBLE, {
      createdTrainSetsCount: 4,
      assignedOrdersCount: 9,
      createdTrainSetCodes: ['T-1', 'T-2', 'T-3', 'T-4'],
    });
    const reload = await app.respond('GET', SEARCH, trainSetsPage([trainSet()]));

    expect(reload.request.params.get('page')).toBe('0');
    expect(await app.message()).toBe(
      'Sestaveno vlaků: 4, přiřazeno objednávek: 9. Nové soupravy: T-1, T-2, T-3, …',
    );
    expect(app.table()).toHaveLength(1);
    expect(app.button(ASSEMBLE_BUTTON).disabled).toBe(false);
  });

  it('oznámí, když nebylo co sestavit', async () => {
    const app = await startApp('/train-overview', ADMIN);
    await app.respond('GET', SEARCH, trainSetsPage([]));

    await app.click(ASSEMBLE_BUTTON);
    await app.respond('POST', ASSEMBLE, {
      createdTrainSetsCount: 0,
      assignedOrdersCount: 0,
      createdTrainSetCodes: [],
    });
    await app.respond('GET', SEARCH, trainSetsPage([]));

    expect(await app.message()).toBe('Žádné nové vlaky nebylo možné sestavit.');
  });

  it.each([
    { status: 403, message: 'K aktualizaci spojení vlaků nemáte oprávnění.' },
    // Obecnou chybu serveru hlásí interceptor, stránka ji nesmí přepsat vlastní hláškou.
    { status: 500, message: 'Server je momentálně nedostupný. Zkuste to prosím později.' },
  ])('chybu $status při sestavení ohlásí a nechá seznam být', async ({ status, message }) => {
    const app = await startApp('/train-overview', ADMIN);
    await app.respond('GET', SEARCH, trainSetsPage([trainSet()]));

    await app.click(ASSEMBLE_BUTTON);
    await app.fail('POST', ASSEMBLE, status);

    expect(await app.message()).toBe(message);
    expect(app.table()).toHaveLength(1);
    expect(app.button(ASSEMBLE_BUTTON).disabled).toBe(false);
  });
});
