import { MatSelectHarness } from '@angular/material/select/testing';

import { OrderCreateRequestDTO } from 'src/app/order/order';
import { StationDTO } from 'src/app/station/station';
import { CUSTOMER } from './support/fake-oidc';
import {
  BRNO,
  calculation,
  cargoTypes,
  confirmedOrder,
  iso,
  order,
  orderDetail,
  PRAHA,
  stationsPage,
} from './support/fixtures';
import { setupIntegrationTests, startApp, TestApp, textOf } from './support/test-app';

const STATIONS = '/api/stations/search';
const CARGO_TYPES = '/api/cargo-types/all';
const CALCULATE = '/api/orders/calculate';
const DETAIL = '/api/orders/order-1';

/** Objednávka, kterou vyplní `fillForm`. */
const FILLED: OrderCreateRequestDTO = {
  name: 'Dřevo do Brna',
  preferredDeparture: iso(2026, 12, 20, 8),
  preferredArrival: iso(2026, 12, 23, 18, 30),
  route: { stationFrom: PRAHA.id, stationTo: BRNO.id },
  cargo: { cargoTypeId: 1, volume: 50, weight: 20.5 },
};

async function selectStation(app: TestApp, label: string, station: StationDTO): Promise<void> {
  await app.click(app.field(label));
  await app.respond('GET', STATIONS, stationsPage([PRAHA, BRNO]));
  await app.click(station.name);
}

/** Pole data a času pod daným nadpisem. */
const dateTime = (app: TestApp, heading: string): HTMLElement =>
  app.all('app-date-time-field').find((f) => textOf(f.querySelector('h3')!) === heading)!;

async function fillDateTime(app: TestApp, heading: string, date: string, time: string) {
  await app.fill('Datum', date, dateTime(app, heading));
  await app.fill('Čas', time, dateTime(app, heading));
}

async function fillForm(app: TestApp): Promise<void> {
  await app.fill('Název', '  Dřevo do Brna ');
  const cargoType = await app.loader.getHarness(
    MatSelectHarness.with({ ancestor: 'app-order-form' }),
  );
  await cargoType.clickOptions({ text: 'Dřevo' });
  await app.fill('Objem', '50');
  await app.fill('Hmotnost', '20.5');
  await selectStation(app, 'Výchozí stanice', PRAHA);
  await selectStation(app, 'Cílová stanice', BRNO);
  await fillDateTime(app, 'Preferovaný odjezd', '20. 12. 2026', '08:00');
  await fillDateTime(app, 'Preferovaný příjezd', '23. 12. 2026', '18:30');
}

async function openNewOrder(): Promise<TestApp> {
  const app = await startApp('/new-order', CUSTOMER);
  await app.respond('GET', CARGO_TYPES, cargoTypes());
  return app;
}

async function openEdit(detail = orderDetail()): Promise<TestApp> {
  const app = await startApp('/order-overview/order-1/edit', CUSTOMER);
  await app.respond('GET', DETAIL, detail);
  return app;
}

describe('Nová objednávka', () => {
  setupIntegrationTests();

  it('projde od formuláře přes kalkulaci až na detail vytvořené objednávky', async () => {
    const app = await openNewOrder();
    expect(app.button('Spočítat cenu').disabled).toBe(true);

    await fillForm(app);
    await app.click('Spočítat cenu');

    const calculate = await app.respond('POST', CALCULATE, calculation());
    expect(calculate.request.body).toEqual({ ...FILLED.route, ...FILLED.cargo });

    expect(app.value('Název')).toBe('Dřevo do Brna');
    expect(app.value('Preferovaný příjezd')).toBe('23. 12. 2026 18:30');
    expect(app.value('Počet vagónů')).toBe('2');
    expect(app.value('Zbývající kapacita v posledním vagónu')).toBe('12,5 t / 30 m³');
    expect(app.value('Celková maximální cena')).toBe('125 000 Kč');
    expect(app.texts('.leaflet-tooltip')).toEqual(['Praha-Libeň', 'Brno hl.n.']);

    await app.click('Objednat');
    const create = await app.respond('POST', '/api/orders', {
      order: order({ id: 'order-99' }),
      routeLengthKm: 255.4,
    });
    expect(create.request.body).toEqual(FILLED);

    expect(app.url).toBe('/order-overview/order-99');
    await app.respond('GET', '/api/orders/order-99', orderDetail(order({ id: 'order-99' })));
    expect(app.texts('h1')).toEqual(['ORD-0001']);
  });

  it('z kalkulace se lze vrátit k vyplněnému formuláři', async () => {
    const app = await openNewOrder();
    await fillForm(app);
    await app.click('Spočítat cenu');
    await app.respond('POST', CALCULATE, calculation());

    await app.click('Zpět k úpravám');
    expect(app.input('Cílová stanice').value).toBe(BRNO.name);
    await app.fill('Objem', '80');
    await app.click('Spočítat cenu');

    const request = await app.respond('POST', CALCULATE, calculation());
    expect(request.request.body).toMatchObject({ volume: 80, weight: 20.5 });
    expect(app.value('Objem')).toBe('80 m³');
  });

  it('nevalidní údaje vysvětlí a nedovolí odeslat', async () => {
    const app = await openNewOrder();
    await fillForm(app);
    expect(app.button('Spočítat cenu').disabled).toBe(false);

    await app.fill('Hmotnost', '1501');
    expect(app.texts('mat-error', app.field('Hmotnost'))).toEqual(['Maximální hodnota je 1500.']);

    // Nejdřív za 7 dní, testy běží 1. 12. 2026.
    await fillDateTime(app, 'Preferovaný odjezd', '5. 12. 2026', '08:00');
    expect(app.texts('mat-error', dateTime(app, 'Preferovaný odjezd'))).toEqual([
      'Termín musí být alespoň 7 dní dopředu.',
    ]);

    await fillDateTime(app, 'Preferovaný odjezd', '22. 12. 2026', '08:00');
    expect(app.texts('mat-error', dateTime(app, 'Preferovaný odjezd'))).toEqual([]);
    expect(app.texts('mat-error', dateTime(app, 'Preferovaný příjezd'))).toEqual([
      'Zvolené datum je příliš brzy.',
    ]);

    expect(app.button('Spočítat cenu').disabled).toBe(true);
  });

  it('odmítne stejnou výchozí a cílovou stanici', async () => {
    const app = await openNewOrder();
    await fillForm(app);

    await selectStation(app, 'Cílová stanice', PRAHA);

    expect(app.page).toContain('Výchozí a cílová stanice nesmí být stejné.');
    expect(app.button('Spočítat cenu').disabled).toBe(true);
  });

  it('když mezi stanicemi nevede trasa, zůstane na formuláři s hláškou', async () => {
    const app = await openNewOrder();
    await fillForm(app);
    await app.click('Spočítat cenu');
    await app.fail('POST', CALCULATE, 400);

    expect(app.texts('.alert-error')).toEqual([
      'Zadané údaje nelze zpracovat. Zkontrolujte stanice – mezi nimi nemusí vést trasa.',
    ]);
    expect(app.input('Název').value).toContain('Dřevo do Brna');
    expect(app.button('Spočítat cenu').disabled).toBe(false);
  });

  it('chyba serveru při vytvoření nechá souhrn otevřený a požadavek sama neopakuje', async () => {
    const app = await openNewOrder();
    await fillForm(app);
    await app.click('Spočítat cenu');
    await app.respond('POST', CALCULATE, calculation());

    await app.click('Objednat');
    await app.fail('POST', '/api/orders', 500);

    expect(app.url).toBe('/new-order');
    expect(app.texts('.alert-error')).toEqual(['Objednávku se nepodařilo vytvořit.']);
    // Hláška se ukáže hned po první chybě, tedy bez čekání na opakování.
    expect(app.button('Objednat').disabled).toBe(false);
  });
});

describe('Výběr stanice', () => {
  setupIntegrationTests();

  it('hledá podle textu, zahodí starší odpověď a načítá další stránky', async () => {
    const app = await openNewOrder();
    await app.click(app.field('Výchozí stanice'));
    const initial = await app.request('GET', STATIONS);

    const search = app.get('.dropdown input') as HTMLInputElement;
    await app.type(search, 'pra');
    expect(initial.cancelled).toBe(true);

    const first = await app.respond('GET', STATIONS, stationsPage([PRAHA], { totalCount: 21 }));
    expect(first.request.params.get('query')).toBe('pra');
    expect(app.texts('.option')).toEqual(['Praha-Libeň']);

    await app.click('Načíst další záznamy');
    const vrsovice = { id: 'station-vrsovice', name: 'Praha-Vršovice' };
    const second = await app.respond(
      'GET',
      STATIONS,
      stationsPage([vrsovice], { totalCount: 21, pageNumber: 1 }),
    );
    expect(second.request.params.toString()).toBe('page=1&size=20&query=pra');
    expect(app.texts('.option')).toEqual(['Praha-Libeň', 'Praha-Vršovice']);
    expect(app.buttons('Načíst další záznamy')).toHaveLength(0);

    await app.click('Praha-Vršovice');
    expect(app.input('Výchozí stanice').value).toBe('Praha-Vršovice');
    expect(app.all('.dropdown')).toHaveLength(0);
  });

  it('oznámí, že nic nenašel', async () => {
    const app = await openNewOrder();
    await app.click(app.field('Výchozí stanice'));
    await app.respond('GET', STATIONS, stationsPage([]));

    expect(app.texts('.dropdown .message')).toEqual(['Nebyly nalezeny žádné stanice.']);
  });
});

describe('Úprava objednávky', () => {
  setupIntegrationTests();

  it('předvyplní formulář, přepočítá cenu, uloží změny a vrátí na detail', async () => {
    const app = await openEdit();
    await app.respond('GET', CARGO_TYPES, cargoTypes());

    expect(app.input('Název').value).toBe('Dřevo do Brna');
    expect(app.input('Výchozí stanice').value).toBe(PRAHA.name);
    expect(app.input('Datum', dateTime(app, 'Preferovaný odjezd')).value).toBe('20. 12. 2026');
    expect(app.input('Čas', dateTime(app, 'Preferovaný příjezd')).value).toBe('18:30');

    await app.fill('Název', 'Dřevo do Brna II');
    await app.fill('Hmotnost', '30');
    await app.click('Spočítat cenu');
    await app.respond('POST', CALCULATE, calculation());
    await app.click('Uložit změny');

    const update = await app.respond('PUT', DETAIL, orderDetail());
    expect(update.request.body).toEqual({
      ...FILLED,
      name: 'Dřevo do Brna II',
      cargo: { ...FILLED.cargo, weight: 30 },
    });

    expect(app.url).toBe('/order-overview/order-1');
    await app.respond('GET', DETAIL, orderDetail());
  });

  it('blízký původní odjezd lze ponechat, ale ne posunout dřív', async () => {
    const app = await openEdit(
      orderDetail(
        order({
          preferredDeparture: iso(2026, 12, 4, 8),
          preferredArrival: iso(2026, 12, 10, 8),
        }),
      ),
    );
    await app.respond('GET', CARGO_TYPES, cargoTypes());

    expect(app.page).toContain('Do původního odjezdu (4. 12. 2026 8:00) zbývá méně než 7 dní.');
    expect(app.button('Spočítat cenu').disabled).toBe(false);

    await fillDateTime(app, 'Preferovaný odjezd', '4. 12. 2026', '07:00');

    expect(app.texts('mat-error', dateTime(app, 'Preferovaný odjezd'))).toEqual([
      'Termín nelze posunout dříve, než je původní odjezd objednávky.',
    ]);
    expect(app.button('Spočítat cenu').disabled).toBe(true);
  });

  it('potvrzenou objednávku upravit nedovolí', async () => {
    const app = await openEdit(orderDetail(confirmedOrder()));

    expect(app.page).toContain('Objednávku již nelze upravit, protože už není ve frontě');
    expect(app.all('app-order-form')).toHaveLength(0);

    await app.click('Zrušit');
    expect(app.url).toBe('/order-overview/order-1');
    await app.respond('GET', DETAIL, orderDetail(confirmedOrder()));
  });

  it('potvrzení objednávky během úprav ohlásí při ukládání', async () => {
    const app = await openEdit();
    await app.respond('GET', CARGO_TYPES, cargoTypes());
    await app.click('Spočítat cenu');
    await app.respond('POST', CALCULATE, calculation());

    await app.click('Uložit změny');
    await app.fail('PUT', DETAIL, 409);

    expect(app.texts('.alert-error')).toEqual([
      'Objednávku již nelze upravit – mezitím byla potvrzena. Vraťte se na její detail.',
    ]);
  });
});
