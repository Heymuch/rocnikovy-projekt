import { CargoTypesResponseDTO } from 'src/app/cargo/cargo';
import {
  OrderCalculateResponseDTO,
  OrderDetailResponseDTO,
  OrderDTO,
  OrderOverviewResponseDTO,
} from 'src/app/order/order';
import { OrderStatus } from 'src/app/order/order-status/order-status';
import { PaginatedStationResponseDTO, StationDTO } from 'src/app/station/station';
import {
  TrainSetDetailResponseDTO,
  TrainSetOverviewDTO,
  TrainSetOverviewResponseDTO,
  UserDTO,
} from 'src/app/train-set/train-set';
import { UserOverview, UsersSearchResponse } from 'src/app/users/users';
import { CUSTOMER } from './fake-oidc';

// Odpovědi serveru. Typy DTO hlídají, že odpovídají tomu, co aplikace čeká.

/** ISO čas z místního data, aby testy nezávisely na časovém pásmu počítače. */
export const iso = (year: number, month: number, day: number, hour = 0, minute = 0): string =>
  new Date(year, month - 1, day, hour, minute).toISOString();

export const PRAHA: StationDTO = { id: 'station-praha', name: 'Praha-Libeň' };
export const BRNO: StationDTO = { id: 'station-brno', name: 'Brno hl.n.' };

const WOOD = { id: 1, name: 'WOOD' };
const COAL = { id: 2, name: 'COAL' };
const WAGON = { id: 7, name: 'Eas-u' };
const RAILWAY_NODES = [
  { id: PRAHA.id, latitude: 50.1, longitude: 14.5 },
  { id: 'node-1', latitude: 49.6, longitude: 15.6 },
  { id: BRNO.id, latitude: 49.19, longitude: 16.61 },
];
const ROUTE = RAILWAY_NODES.map((node) => node.id);

const customer: UserDTO = { id: CUSTOMER.id, name: CUSTOMER.name, email: CUSTOMER.email };

export const trainSet = (partial: Partial<TrainSetOverviewDTO> = {}): TrainSetOverviewDTO => ({
  id: 'train-1',
  code: 'TRAIN-2026-ABC123',
  locomotiveId: 3,
  departureDate: iso(2026, 12, 11, 6),
  arrivalDate: iso(2026, 12, 11, 20),
  expirationDate: iso(2026, 12, 10, 6),
  stationFromId: PRAHA.id,
  stationToId: BRNO.id,
  ...partial,
});

export const order = (partial: Partial<OrderDTO> = {}): OrderDTO => ({
  id: 'order-1',
  userId: CUSTOMER.id,
  trainSetId: null,
  name: 'Dřevo do Brna',
  status: OrderStatus.IN_QUEUE,
  code: 'ORD-0001',
  totalPrice: 125000,
  loadDate: iso(2026, 12, 19, 8),
  unloadDate: iso(2026, 12, 24, 8),
  preferredDeparture: iso(2026, 12, 20, 8),
  preferredArrival: iso(2026, 12, 23, 18, 30),
  route: { id: 'route-1', stationFrom: PRAHA.id, stationTo: BRNO.id, route: ROUTE },
  cargo: {
    id: 'cargo-1',
    cargoTypeId: WOOD.id,
    volume: 50,
    weight: 20.5,
    wagonId: 7,
    wagonCount: 2,
  },
  ...partial,
});

/** Objednávka zařazená do vlaku `train-1`. */
export const confirmedOrder = (partial: Partial<OrderDTO> = {}): OrderDTO =>
  order({ status: OrderStatus.CONFIRMED, trainSetId: 'train-1', ...partial });

const page = (totalCount: number, pageNumber: number, size: number) => ({
  page: pageNumber,
  size,
  totalCount,
  totalPages: Math.ceil(totalCount / size),
});

export const ordersPage = (
  items: OrderDTO[],
  { totalCount = items.length, pageNumber = 0, withUsers = false } = {},
): OrderOverviewResponseDTO => ({
  items,
  extend: {
    trainSets: [trainSet()],
    cargoTypes: [WOOD, COAL],
    stations: [PRAHA, BRNO],
    users: withUsers ? [customer] : null,
  },
  ...page(totalCount, pageNumber, 10),
});

export const orderDetail = (
  item: OrderDTO = order(),
  { withUsers = false } = {},
): OrderDetailResponseDTO => ({
  order: item,
  routeLengthKm: 255.4,
  statusHistory: [
    { id: 'history-1', status: OrderStatus.IN_QUEUE, changedAt: iso(2026, 11, 28, 9) },
    ...(item.status === OrderStatus.IN_QUEUE
      ? []
      : [{ id: 'history-2', status: item.status, changedAt: iso(2026, 11, 30, 2) }]),
  ],
  extend: {
    trainSets: item.trainSetId ? [trainSet()] : [],
    cargoTypes: [WOOD],
    stations: [PRAHA, BRNO],
    wagons: [WAGON],
    users: withUsers ? [customer] : null,
    railwayNodes: RAILWAY_NODES,
  },
});

export const calculation = (): OrderCalculateResponseDTO => ({
  totalPrice: 125000,
  priceBreakdown: {
    wagonFixedPrice: 10000,
    wagonDistancePrice: 25000,
    wagonsTotalPrice: 35000,
    energyPrice: 40000,
    maxLocomotivePrice: 50000,
  },
  routeLengthKm: 255.4,
  wagonCount: 2,
  remainingWagonCapacity: { weight: 12.5, volume: 30 },
  wagon: WAGON,
  cargoType: WOOD,
  route: ROUTE,
  extend: { railwayNodes: RAILWAY_NODES },
});

export const cargoTypes = (): CargoTypesResponseDTO => ({ items: [WOOD, COAL] });

export const stationsPage = (
  items: StationDTO[],
  { totalCount = items.length, pageNumber = 0 } = {},
): PaginatedStationResponseDTO => ({ items, ...page(totalCount, pageNumber, 20) });

export const trainSetsPage = (
  items: TrainSetOverviewDTO[],
  { totalCount = items.length, pageNumber = 0 } = {},
): TrainSetOverviewResponseDTO => ({
  items,
  extend: { stations: [PRAHA, BRNO] },
  ...page(totalCount, pageNumber, 10),
});

export const trainSetDetail = (): TrainSetDetailResponseDTO => ({
  id: 'train-1',
  code: 'TRAIN-2026-ABC123',
  stationFromId: PRAHA.id,
  stationToId: BRNO.id,
  departureDate: iso(2026, 12, 11, 6),
  arrivalDate: iso(2026, 12, 11, 20),
  expirationDate: iso(2026, 12, 10, 6),
  totalWagons: 2,
  totalPrice: 98000,
  routeLengthKm: 255.4,
  route: ROUTE,
  orders: [{ order: confirmedOrder(), user: customer }],
  extend: {
    stations: [PRAHA, BRNO],
    locomotives: [{ id: 3, name: 'Vectron' }],
    wagons: [WAGON],
    railwayNodes: RAILWAY_NODES,
    cargoTypes: [WOOD],
  },
});

export const userOverview = (partial: Partial<UserOverview> = {}): UserOverview => ({
  ...customer,
  isBlocked: false,
  ordersCount: 4,
  totalSpent: 250000,
  lastActivityAt: iso(2026, 11, 30, 15, 45),
  ...partial,
});

export const usersPage = (items: UserOverview[]): UsersSearchResponse => ({
  items,
  ...page(items.length, 0, 25),
});
