import {
  TrainSetDetail,
  TrainSetDetailResponseDTO,
  TrainSetOrderDetail,
  TrainSetOverview,
  TrainSetOverviewResponseDTO,
} from 'src/app/train-set/train-set';

import { OrderTrainSet } from 'src/app/order/order';
import { transformRoutePoints } from 'src/app/commons/route-map/route-map.transformer';
import { indexById } from 'src/app/commons/index-by-id';

export function transformTrainSetsResponse(
  response: TrainSetOverviewResponseDTO,
): TrainSetOverview[] {
  if (!response || !response.items) {
    return [];
  }

  const stationsMap = indexById(response.extend?.stations);

  return response.items.map((trainSet) => {
    const stationFrom = stationsMap.get(trainSet.stationFromId) ?? null;
    const stationTo = stationsMap.get(trainSet.stationToId) ?? null;

    return {
      ...trainSet,
      stationFrom,
      stationTo,
    };
  });
}

export function transformTrainSetDetailResponse(
  response: TrainSetDetailResponseDTO,
): TrainSetDetail {
  const stationsMap = indexById(response.extend?.stations);
  const cargoTypesMap = indexById(response.extend?.cargoTypes);

  const trainSet: OrderTrainSet = {
    id: response.id,
    code: response.code,
    departureDate: response.departureDate,
    arrivalDate: response.arrivalDate,
  };

  const orders: TrainSetOrderDetail[] = response.orders.map(({ order, user }) => ({
    ...order,
    user,
    trainSet,

    stationFrom: order.route?.stationFrom
      ? (stationsMap.get(order.route.stationFrom) ?? null)
      : null,

    stationTo: order.route?.stationTo ? (stationsMap.get(order.route.stationTo) ?? null) : null,

    cargoType: order.cargo ? (cargoTypesMap.get(order.cargo.cargoTypeId) ?? null) : null,
  }));

  const routePoints = transformRoutePoints(response.route, response.extend?.railwayNodes);

  return {
    ...response,
    stationFrom: response.stationFromId ? (stationsMap.get(response.stationFromId) ?? null) : null,
    stationTo: response.stationToId ? (stationsMap.get(response.stationToId) ?? null) : null,
    locomotives: response.extend?.locomotives ?? [],
    wagons: response.extend?.wagons ?? [],
    orders,
    routePoints,
  };
}
