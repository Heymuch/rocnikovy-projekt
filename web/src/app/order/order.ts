import { OrderStatus } from 'src/app/order/order-status/order-status';
import { TrainSetDTO, WagonDTO, UserDTO } from 'src/app/train-set/train-set';
import { StationDTO } from 'src/app/station/station';
import { CargoDTO, CargoTypeDTO } from 'src/app/cargo/cargo';
import { RailwayNodeDTO, RoutePoint } from 'src/app/commons/route-map/route-map.model';

export type RouteDTO = {
  id: string;
  stationFrom: string;
  stationTo: string;
  route?: string[] | null;
};

export type OrderDTO = {
  id: string;
  userId: string;
  trainSetId?: string | null;
  name: string;
  status: OrderStatus;
  code: string;
  totalPrice: number;
  loadDate: string;
  unloadDate: string;
  preferredDeparture: string;
  preferredArrival: string;
  route: RouteDTO;
  cargo: CargoDTO;
};

export type OrderExtendDTO = {
  trainSets?: TrainSetDTO[];
  cargoTypes?: CargoTypeDTO[];
  stations?: StationDTO[];
  users?: UserDTO[] | null;
};

export type OrderOverviewResponseDTO = {
  items: OrderDTO[];
  extend: OrderExtendDTO;
  page: number;
  size: number;
  totalCount: number;
  totalPages: number;
};

// Údaje o vlaku, které potřebuje tabulka objednávek (skutečné časy).
// Plný TrainSetDTO z /orders/search sem pasuje; detail vlaku ho skládá ze svých polí.
export type OrderTrainSet = Pick<TrainSetDTO, 'id' | 'code' | 'departureDate' | 'arrivalDate'>;

// UI modely - hlavní pro Frontend
export type OrderOverview = OrderDTO & {
  stationFrom?: StationDTO | null;
  stationTo?: StationDTO | null;
  trainSet?: OrderTrainSet | null;
  cargoType: CargoTypeDTO | null;
  user?: UserDTO | null;
};

export type OrderDetailDTO = Omit<OrderDTO, 'loadDate' | 'unloadDate' | 'route' | 'cargo'> & {
  loadDate: string | null;
  unloadDate: string | null;
  route: RouteDTO | null;
  cargo: CargoDTO | null;
};

export type OrderDetailExtendDTO = {
  trainSets?: TrainSetDTO[] | null;
  cargoTypes?: CargoTypeDTO[] | null;
  stations?: StationDTO[] | null;
  wagons?: WagonDTO[] | null;
  users?: UserDTO[] | null;
  railwayNodes?: RailwayNodeDTO[] | null;
};

export type OrderStatusHistoryDTO = {
  id: string;
  status: OrderStatus;
  changedAt: string;
};

export type OrderDetailResponseDTO = {
  order: OrderDetailDTO;
  routeLengthKm?: number | null;
  statusHistory: OrderStatusHistoryDTO[];
  extend?: OrderDetailExtendDTO | null;
};

// UI model detailu objednávky
export type OrderDetail = OrderDetailDTO & {
  stationFrom: StationDTO | null;
  stationTo: StationDTO | null;
  trainSet: TrainSetDTO | null;
  cargoType: CargoTypeDTO | null;
  wagon: WagonDTO | null;
  user: UserDTO | null;
  routeLengthKm: number | null;
  routePoints: RoutePoint[];
  statusHistory: OrderStatusHistoryDTO[];
};

export type OrderCalculateRequestDTO = {
  stationFrom: string;
  stationTo: string;
  cargoTypeId: number;
  volume: number;
  weight: number;
};

export type OrderPriceBreakdown = {
  wagonFixedPrice: number;
  wagonDistancePrice: number;
  wagonsTotalPrice: number;
  energyPrice: number;
  maxLocomotivePrice: number;
};

export type RemainingWagonCapacity = {
  weight: number;
  volume: number;
};

export type OrderCalculateResponseDTO = {
  totalPrice: number;
  priceBreakdown: OrderPriceBreakdown;
  routeLengthKm: number;
  wagonCount: number;
  remainingWagonCapacity: RemainingWagonCapacity;
  wagon: WagonDTO;
  cargoType: CargoTypeDTO;
  route: string[];
  extend?: {
    railwayNodes?: RailwayNodeDTO[] | null;
  } | null;
};

// UI model pro krok souhrnu (s přemapovanými body pro mapu)
export type OrderCalculation = {
  totalPrice: number;
  priceBreakdown: OrderPriceBreakdown;
  routeLengthKm: number;
  wagonCount: number;
  remainingWagonCapacity: RemainingWagonCapacity;
  wagon: WagonDTO;
  cargoType: CargoTypeDTO;
  routePoints: RoutePoint[];
};

export type OrderCreateRequestDTO = {
  name: string;
  preferredDeparture: string;
  preferredArrival: string;
  route: {
    stationFrom: string;
    stationTo: string;
  };
  cargo: {
    cargoTypeId: number;
    volume: number;
    weight: number;
  };
};

export type OrderCreateResponseDTO = {
  order: OrderDetailDTO;
  routeLengthKm?: number | null;
};
