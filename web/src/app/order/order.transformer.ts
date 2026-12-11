import {
  OrderOverview,
  OrderOverviewResponseDTO,
  OrderDetail,
  OrderDetailResponseDTO, OrderCalculateResponseDTO, OrderCalculation
} from 'src/app/order/order';

import {
  transformRoutePoints
} from 'src/app/commons/route-map/route-map.transformer';
import { indexById } from 'src/app/commons/index-by-id';

export function transformOrdersResponse(response: OrderOverviewResponseDTO): OrderOverview[] {
  // Ochrana před chybějícími daty
  if (!response || !response.items) {
    return [];
  }

  const stationsMap = indexById(response.extend?.stations);
  const trainSetsMap = indexById(response.extend?.trainSets);
  const cargoTypesMap = indexById(response.extend?.cargoTypes);
  const usersMap = indexById(response.extend?.users);

  return response.items.map(order => {
    const stationFrom = order.route?.stationFrom
      ? stationsMap.get(order.route.stationFrom) ?? null
      : null;
    const stationTo = order.route?.stationTo
      ? stationsMap.get(order.route.stationTo) ?? null
      : null;
    const trainSet = order.trainSetId ? trainSetsMap.get(order.trainSetId) ?? null : null;
    const cargoType = order.cargo ? cargoTypesMap.get(order.cargo.cargoTypeId) ?? null : null;
    const user = order.userId ? usersMap.get(order.userId) ?? null : null;

    return {
      ...order,
      stationFrom,
      stationTo,
      trainSet,
      cargoType,
      user
    };
  });
}

export function transformOrderDetailResponse(
  response: OrderDetailResponseDTO
): OrderDetail {

  const {order, extend} = response;

  const stationFrom = extend?.stations?.find(
    station => station.id === order.route?.stationFrom
  ) ?? null;

  const stationTo = extend?.stations?.find(
    station => station.id === order.route?.stationTo
  ) ?? null;

  const trainSet = extend?.trainSets?.find(
    train => train.id === order.trainSetId
  ) ?? null;

  const cargoType = extend?.cargoTypes?.find(
    cargoType => cargoType.id === order.cargo?.cargoTypeId
  ) ?? null;

  const wagon = extend?.wagons?.find(
    wagon => wagon.id === order.cargo?.wagonId
  ) ?? null;

  const user = extend?.users?.find(
    user => user.id === order.userId
  ) ?? null;

  const routePoints = transformRoutePoints(
    order.route?.route,
    extend?.railwayNodes
  );

  return {
    ...order,
    stationFrom,
    stationTo,
    trainSet,
    cargoType,
    wagon,
    user,
    routeLengthKm: response.routeLengthKm ?? null,
    routePoints,
    statusHistory: [...(response.statusHistory ?? [])]
      .sort((a, b) =>
        new Date(a.changedAt).getTime() -
        new Date(b.changedAt).getTime()
      )
  };
}

export function transformOrderCalculationResponse(
  response: OrderCalculateResponseDTO,
): OrderCalculation {
  return {
    totalPrice: response.totalPrice,
    priceBreakdown: response.priceBreakdown,
    routeLengthKm: response.routeLengthKm,
    wagonCount: response.wagonCount,
    remainingWagonCapacity: response.remainingWagonCapacity,
    wagon: response.wagon,
    cargoType: response.cargoType,
    routePoints: transformRoutePoints(
      response.route,
      response.extend?.railwayNodes,
    ),
  };
}
