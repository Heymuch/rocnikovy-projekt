import {
  OrderOverview,
  OrderOverviewResponseDTO,
  OrderDetail,
  OrderDetailResponseDTO, OrderCalculateResponseDTO, OrderCalculation
} from 'src/app/order/order';

import {
  transformRoutePoints
} from 'src/app/commons/route-map/route-map.transformer';

export function transformOrdersResponse(response: OrderOverviewResponseDTO): OrderOverview[] {
  // Ochrana před chybějícími daty
  if (!response || !response.items) {
    return [];
  }

  const stationsMap = response.extend?.stations?.reduce((acc, station) => {
    acc[station.id] = station;
    return acc;
  }, {} as Record<string, any>) || {};

  const trainSetsMap = response.extend?.trainSets?.reduce((acc, trainSet) => {
    acc[trainSet.id] = trainSet;
    return acc;
  }, {} as Record<string, any>) || {};

  const cargoTypesMap = response.extend?.cargoTypes?.reduce((acc, cargoType) => {
    acc[cargoType.id] = cargoType;
    return acc;
  }, {} as Record<number, any>) || {};

  const usersMap = response.extend?.users?.reduce((acc, user) => {
    acc[user.id] = user;
    return acc;
  }, {} as Record<string, any>) || {};

  return response.items.map(order => {
    const stationFrom = order.route?.stationFrom ? stationsMap[order.route.stationFrom] : null;
    const stationTo = order.route?.stationTo ? stationsMap[order.route.stationTo] : null;
    const trainSet = order.trainSetId ? trainSetsMap[order.trainSetId] : null;
    const cargoType = order.cargo ? cargoTypesMap[order.cargo.cargoTypeId] : null;
    const user = order.userId ? (usersMap[order.userId] ?? null) : null;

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
