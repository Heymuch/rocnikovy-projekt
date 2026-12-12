import {
  transformTrainSetDetailResponse,
  transformTrainSetsResponse,
} from './train-set.transformer';
import {
  TrainSetDetailResponseDTO,
  TrainSetOverviewDTO,
  TrainSetOverviewResponseDTO,
} from './train-set';
import { OrderDTO } from 'src/app/order/order';
import { OrderStatus } from 'src/app/order/order-status/order-status';

const pardubice = { id: 's1', name: 'Pardubice hl. n.' };
const brno = { id: 's2', name: 'Brno hl. n.' };
const user = { id: 'u1', name: 'Harry Potter', email: 'harry@feicargo.cz' };

function trainDto(overrides: Partial<TrainSetOverviewDTO> = {}): TrainSetOverviewDTO {
  return {
    id: 't1',
    code: 'VL-001',
    locomotiveId: 1,
    departureDate: '2026-12-20T08:00:00Z',
    arrivalDate: '2026-12-20T14:00:00Z',
    expirationDate: '2026-12-19T08:00:00Z',
    stationFromId: 's1',
    stationToId: 's2',
    ...overrides,
  };
}

function orderDto(): OrderDTO {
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
    preferredDeparture: '2026-12-20T09:00:00Z',
    preferredArrival: '2026-12-20T15:00:00Z',
    route: { id: 'r1', stationFrom: 's1', stationTo: 's2' },
    cargo: { id: 'c1', cargoTypeId: 3, volume: 50, weight: 20, wagonId: 7, wagonCount: 1 },
  };
}

describe('transformTrainSetsResponse (přehled vlaků)', () => {
  function response(
    items: TrainSetOverviewDTO[],
    stations = [pardubice, brno],
  ): TrainSetOverviewResponseDTO {
    return {
      items,
      extend: { stations },
      page: 0,
      size: 10,
      totalCount: items.length,
      totalPages: 1,
    };
  }

  it('k vlaku připojí výchozí a cílovou stanici', () => {
    const [train] = transformTrainSetsResponse(response([trainDto()]));

    expect(train.stationFrom).toEqual(pardubice);
    expect(train.stationTo).toEqual(brno);
    expect(train.code).toBe('VL-001');
  });

  it('neznámá stanice dá null', () => {
    const [train] = transformTrainSetsResponse(response([trainDto({ stationToId: 'neexistuje' })]));

    expect(train.stationTo).toBeNull();
  });

  it('chybějící odpověď dá prázdný seznam', () => {
    expect(transformTrainSetsResponse(null as unknown as TrainSetOverviewResponseDTO)).toEqual([]);
  });
});

describe('transformTrainSetDetailResponse (detail vlaku)', () => {
  function detailResponse(
    overrides: Partial<TrainSetDetailResponseDTO> = {},
  ): TrainSetDetailResponseDTO {
    return {
      id: 't1',
      code: 'VL-001',
      stationFromId: 's1',
      stationToId: 's2',
      departureDate: '2026-12-20T08:00:00Z',
      arrivalDate: '2026-12-20T14:00:00Z',
      expirationDate: '2026-12-19T08:00:00Z',
      totalWagons: 3,
      totalPrice: 40000,
      routeLengthKm: 250,
      route: ['n1', 'n2'],
      orders: [{ order: orderDto(), user }],
      extend: {
        stations: [pardubice, brno],
        locomotives: [{ id: 1, name: '363' }],
        wagons: [{ id: 7, name: 'Eas' }],
        cargoTypes: [{ id: 3, name: 'WOOD' }],
        railwayNodes: [
          { id: 'n1', latitude: 50.03, longitude: 15.76 },
          { id: 'n2', latitude: 49.19, longitude: 16.61 },
        ],
      },
      ...overrides,
    };
  }

  it('připojí stanice, lokomotivy, vagóny a body trasy', () => {
    const detail = transformTrainSetDetailResponse(detailResponse());

    expect(detail.stationFrom).toEqual(pardubice);
    expect(detail.stationTo).toEqual(brno);
    expect(detail.locomotives).toEqual([{ id: 1, name: '363' }]);
    expect(detail.wagons).toEqual([{ id: 7, name: 'Eas' }]);
    expect(detail.routePoints).toHaveLength(2);
  });

  it('objednávky dostanou zadavatele, stanice, typ zboží a skutečné časy vlaku', () => {
    const [order] = transformTrainSetDetailResponse(detailResponse()).orders;

    expect(order.user).toEqual(user);
    expect(order.stationFrom).toEqual(pardubice);
    expect(order.cargoType).toEqual({ id: 3, name: 'WOOD' });
    // Tabulka objednávek podle `trainSet` ukáže čas vlaku místo preferovaného.
    expect(order.trainSet).toEqual({
      id: 't1',
      code: 'VL-001',
      departureDate: '2026-12-20T08:00:00Z',
      arrivalDate: '2026-12-20T14:00:00Z',
    });
  });

  it('bez `extend` vrátí null stanice a prázdné seznamy', () => {
    const detail = transformTrainSetDetailResponse(detailResponse({ extend: null }));

    expect(detail.stationFrom).toBeNull();
    expect(detail.locomotives).toEqual([]);
    expect(detail.wagons).toEqual([]);
    expect(detail.routePoints).toEqual([]);
    expect(detail.orders[0].cargoType).toBeNull();
  });
});
