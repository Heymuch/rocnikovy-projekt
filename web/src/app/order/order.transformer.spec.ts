import {
  transformOrderCalculationResponse,
  transformOrderDetailResponse,
  transformOrdersResponse,
} from './order.transformer';
import {
  OrderCalculateResponseDTO,
  OrderDetailResponseDTO,
  OrderDTO,
  OrderOverviewResponseDTO,
} from './order';
import { OrderStatus } from './order-status/order-status';

const stationFrom = { id: 's1', name: 'Pardubice hl. n.' };
const stationTo = { id: 's2', name: 'Brno hl. n.' };
const cargoType = { id: 3, name: 'WOOD' };
const wagon = { id: 7, name: 'Eas' };
const user = { id: 'u1', name: 'Harry Potter', email: 'harry@feicargo.cz' };
const trainSet = {
  id: 't1',
  code: 'VL-001',
  locomotiveId: 1,
  departureDate: '2026-12-20T08:00:00Z',
  arrivalDate: '2026-12-20T14:00:00Z',
  expirationDate: '2026-12-19T08:00:00Z',
};

function orderDto(overrides: Partial<OrderDTO> = {}): OrderDTO {
  return {
    id: 'o1',
    userId: 'u1',
    trainSetId: 't1',
    name: 'Dřevo do Brna',
    status: OrderStatus.CONFIRMED,
    code: 'OBJ-001',
    totalPrice: 12000,
    loadDate: '2026-12-20T06:00:00Z',
    unloadDate: '2026-12-20T16:00:00Z',
    preferredDeparture: '2026-12-20T08:00:00Z',
    preferredArrival: '2026-12-20T15:00:00Z',
    route: { id: 'r1', stationFrom: 's1', stationTo: 's2' },
    cargo: { id: 'c1', cargoTypeId: 3, volume: 50, weight: 20, wagonId: 7, wagonCount: 1 },
    ...overrides,
  };
}

describe('transformOrdersResponse (přehled objednávek)', () => {
  function response(
    items: OrderDTO[],
    extend: OrderOverviewResponseDTO['extend'],
  ): OrderOverviewResponseDTO {
    return { items, extend, page: 0, size: 10, totalCount: items.length, totalPages: 1 };
  }

  it('k objednávce připojí stanice, vlak, typ zboží a uživatele z `extend`', () => {
    const [order] = transformOrdersResponse(
      response([orderDto()], {
        stations: [stationFrom, stationTo],
        trainSets: [trainSet],
        cargoTypes: [cargoType],
        users: [user],
      }),
    );

    expect(order.stationFrom).toEqual(stationFrom);
    expect(order.stationTo).toEqual(stationTo);
    expect(order.trainSet).toEqual(trainSet);
    expect(order.cargoType).toEqual(cargoType);
    expect(order.user).toEqual(user);
    expect(order.code).toBe('OBJ-001');
  });

  it('objednávka ve frontě (bez vlaku) má `trainSet` null', () => {
    const [order] = transformOrdersResponse(
      response([orderDto({ trainSetId: null, status: OrderStatus.IN_QUEUE })], {
        trainSets: [trainSet],
      }),
    );

    expect(order.trainSet).toBeNull();
  });

  it('chybějící záznamy v `extend` dají null místo chyby', () => {
    const [order] = transformOrdersResponse(response([orderDto()], {}));

    expect(order.stationFrom).toBeNull();
    expect(order.stationTo).toBeNull();
    expect(order.trainSet).toBeNull();
    expect(order.cargoType).toBeNull();
    expect(order.user).toBeNull();
  });

  it('prázdná nebo chybějící odpověď dá prázdný seznam', () => {
    expect(transformOrdersResponse(response([], {}))).toEqual([]);
    expect(transformOrdersResponse(null as unknown as OrderOverviewResponseDTO)).toEqual([]);
  });
});

describe('transformOrderDetailResponse (detail objednávky)', () => {
  function detailResponse(overrides: Partial<OrderDetailResponseDTO> = {}): OrderDetailResponseDTO {
    return {
      order: {
        ...orderDto(),
        route: { id: 'r1', stationFrom: 's1', stationTo: 's2', route: ['n1', 'n2'] },
      },
      routeLengthKm: 250,
      statusHistory: [],
      extend: {
        stations: [stationFrom, stationTo],
        trainSets: [trainSet],
        cargoTypes: [cargoType],
        wagons: [wagon],
        users: [user],
        railwayNodes: [
          { id: 'n1', latitude: 50.03, longitude: 15.76 },
          { id: 'n2', latitude: 49.19, longitude: 16.61 },
        ],
      },
      ...overrides,
    };
  }

  it('připojí související záznamy včetně vagónu a délky trasy', () => {
    const detail = transformOrderDetailResponse(detailResponse());

    expect(detail.stationFrom).toEqual(stationFrom);
    expect(detail.stationTo).toEqual(stationTo);
    expect(detail.trainSet).toEqual(trainSet);
    expect(detail.cargoType).toEqual(cargoType);
    expect(detail.wagon).toEqual(wagon);
    expect(detail.user).toEqual(user);
    expect(detail.routeLengthKm).toBe(250);
  });

  it('převede trasu na body pro mapu', () => {
    const detail = transformOrderDetailResponse(detailResponse());

    expect(detail.routePoints).toEqual([
      { latitude: 50.03, longitude: 15.76 },
      { latitude: 49.19, longitude: 16.61 },
    ]);
  });

  it('historii stavů seřadí od nejstarší změny', () => {
    const detail = transformOrderDetailResponse(
      detailResponse({
        statusHistory: [
          { id: 'h3', status: OrderStatus.IN_TRANSIT, changedAt: '2026-12-20T08:00:00Z' },
          { id: 'h1', status: OrderStatus.IN_QUEUE, changedAt: '2026-12-01T10:00:00Z' },
          { id: 'h2', status: OrderStatus.CONFIRMED, changedAt: '2026-12-10T09:00:00Z' },
        ],
      }),
    );

    expect(detail.statusHistory.map((h) => h.id)).toEqual(['h1', 'h2', 'h3']);
  });

  it('nemění pořadí historie v původní odpovědi', () => {
    const response = detailResponse({
      statusHistory: [
        { id: 'h2', status: OrderStatus.CONFIRMED, changedAt: '2026-12-10T09:00:00Z' },
        { id: 'h1', status: OrderStatus.IN_QUEUE, changedAt: '2026-12-01T10:00:00Z' },
      ],
    });

    transformOrderDetailResponse(response);

    expect(response.statusHistory.map((h) => h.id)).toEqual(['h2', 'h1']);
  });

  it('bez `extend` a délky trasy vrátí null a prázdné seznamy', () => {
    const detail = transformOrderDetailResponse(
      detailResponse({ extend: null, routeLengthKm: undefined, statusHistory: undefined as never }),
    );

    expect(detail.stationFrom).toBeNull();
    expect(detail.wagon).toBeNull();
    expect(detail.user).toBeNull();
    expect(detail.routeLengthKm).toBeNull();
    expect(detail.routePoints).toEqual([]);
    expect(detail.statusHistory).toEqual([]);
  });
});

describe('transformOrderCalculationResponse (výpočet ceny)', () => {
  it('převezme cenu, vagóny a kapacitu a trasu převede na body pro mapu', () => {
    const response: OrderCalculateResponseDTO = {
      totalPrice: 15000,
      priceBreakdown: {
        wagonFixedPrice: 1000,
        wagonDistancePrice: 4000,
        wagonsTotalPrice: 5000,
        energyPrice: 2000,
        maxLocomotivePrice: 8000,
      },
      routeLengthKm: 250,
      wagonCount: 2,
      remainingWagonCapacity: { weight: 10, volume: 20 },
      wagon,
      cargoType,
      route: ['n1'],
      extend: { railwayNodes: [{ id: 'n1', latitude: 50, longitude: 15 }] },
    };

    const calculation = transformOrderCalculationResponse(response);

    expect(calculation).toEqual({
      totalPrice: 15000,
      priceBreakdown: response.priceBreakdown,
      routeLengthKm: 250,
      wagonCount: 2,
      remainingWagonCapacity: { weight: 10, volume: 20 },
      wagon,
      cargoType,
      routePoints: [{ latitude: 50, longitude: 15 }],
    });
  });
});
