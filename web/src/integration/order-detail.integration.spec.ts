import { ADMIN, CUSTOMER } from './support/fake-oidc';
import { confirmedOrder, order, orderDetail, ordersPage, trainSetDetail } from './support/fixtures';
import { setupIntegrationTests, startApp } from './support/test-app';

const DETAIL = '/api/orders/order-1';
const CANCEL = '/api/orders/order-1/cancel';

describe('Detail objednávky', () => {
  setupIntegrationTests();

  it('objednávka ve frontě ukazuje údaje, historii a trasu na mapě', async () => {
    const app = await startApp('/order-overview/order-1', CUSTOMER);
    const request = await app.respond('GET', DETAIL, orderDetail());

    expect(request.request.headers.get('X-Include')).toBe(
      'trainSet,cargoType,station,wagon,railwayNode',
    );
    expect(app.texts('h1')).toEqual(['ORD-0001']);
    expect(app.value('Typ zboží')).toBe('Dřevo');
    expect(app.value('Hmotnost')).toBe('20,5 t');
    expect(app.value('Maximální možná cena')).toBe('125 000 Kč');
    expect(app.value('Preferovaný odjezd')).toBe('20. 12. 2026 8:00');
    expect(app.value('Přiřazené vagóny')).toBe('2× Eas-u');
    expect(app.value('Vzdálenost')).toBe('255,4 km');
    expect(app.texts('.timeline__date')).toEqual(['28. 11. 2026 9:00']);
    expect(app.texts('.leaflet-tooltip')).toEqual(['Praha-Libeň', 'Brno hl.n.']);
    expect(app.page).not.toContain('Zadavatel');
  });

  it('potvrzenou objednávku už zákazník nemůže upravit ani zrušit', async () => {
    const app = await startApp('/order-overview/order-1', CUSTOMER);
    await app.respond('GET', DETAIL, orderDetail(confirmedOrder()));

    expect(app.buttons('Upravit')).toHaveLength(0);
    expect(app.buttons('Zrušit objednávku')).toHaveLength(0);
    expect(app.value('Odjezd vlaku')).toBe('11. 12. 2026 6:00');
    expect(app.value('Konečná cena')).toBe('125 000 Kč');
    expect(app.page).not.toContain('Přiřazený vlak');
  });

  it('administrátor vidí zadavatele a proklikne se na přiřazený vlak', async () => {
    const app = await startApp('/order-overview/order-1', ADMIN);
    const request = await app.respond(
      'GET',
      DETAIL,
      orderDetail(confirmedOrder(), { withUsers: true }),
    );

    expect(request.request.headers.get('X-Include')).toContain('user');
    expect(app.value('Zadavatel')).toBe('Harry Potter (harry.potter@example.com)');

    await app.click('TRAIN-2026-ABC123');
    await app.respond('GET', '/api/train-sets/train-1', trainSetDetail());

    expect(app.url).toBe('/train-overview/train-1');
    expect(app.texts('h1')).toEqual(['TRAIN-2026-ABC123']);
  });

  it('zrušení po potvrzení odešle požadavek a vrátí na přehled', async () => {
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(true);
    const app = await startApp('/order-overview/order-1', CUSTOMER);
    await app.respond('GET', DETAIL, orderDetail());

    await app.click('Zrušit objednávku');
    expect(confirm).toHaveBeenCalledWith(
      'Opravdu chcete zrušit tuto objednávku? Tuto akci nelze vrátit zpět.',
    );
    expect(app.button('Rušení objednávky…').disabled).toBe(true);

    await app.respond('POST', CANCEL, null);
    expect(app.url).toBe('/order-overview');
    await app.respond('GET', '/api/orders/search', ordersPage([]));
  });

  it('odmítnutí potvrzení nic neodešle', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(false);
    const app = await startApp('/order-overview/order-1', CUSTOMER);
    await app.respond('GET', DETAIL, orderDetail());

    await app.click('Zrušit objednávku');

    expect(app.url).toBe('/order-overview/order-1');
    expect(app.button('Zrušit objednávku').disabled).toBe(false);
  });

  it('když byla objednávka mezitím potvrzena, vysvětlí, proč nešla zrušit', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const app = await startApp('/order-overview/order-1', CUSTOMER);
    await app.respond('GET', DETAIL, orderDetail());

    await app.click('Zrušit objednávku');
    await app.fail('POST', CANCEL, 409);

    expect(app.texts('[role=alert]')).toEqual([
      'Objednávku už nelze zrušit – mezitím byla potvrzena.',
    ]);
    expect(app.url).toBe('/order-overview/order-1');
  });

  it.each([
    { status: 403, message: 'K této objednávce nemáte přístup.' },
    { status: 404, message: 'Objednávka neexistuje nebo už byla zrušena.' },
  ])('chyba $status ukáže konkrétní hlášku a cestu zpět', async ({ status, message }) => {
    const app = await startApp('/order-overview/order-1', CUSTOMER);
    await app.fail('GET', DETAIL, status);

    expect(app.page).toContain(message);
    expect(app.hasMessage()).toBe(false);

    await app.click('Zpět');
    expect(app.url).toBe('/order-overview');
    await app.respond('GET', '/api/orders/search', ordersPage([order()]));
  });
});
