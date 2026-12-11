import {
  TrainSetOverview,
  TrainSetOverviewResponseDTO,
  TrainSetDetail,
  TrainSetDetailResponseDTO,
  TrainSetOrderDetail
} from 'src/app/train-set/train-set';

import {OrderTrainSet} from 'src/app/order/order';
import {
  transformRoutePoints
} from 'src/app/commons/route-map/route-map.transformer';
import { indexById } from 'src/app/commons/index-by-id';

export function transformTrainSetsResponse(
  response: TrainSetOverviewResponseDTO
): TrainSetOverview[] {

  // Ochrana před chybějícími daty
  if (!response || !response.items) {
    return [];
  }

  // Příprava mapy stanic podle jejich ID
  const stationsMap = indexById(response.extend?.stations);

  // Přiřazení stanic k jednotlivým vlakům
  return response.items.map(trainSet => {

    const stationFrom = stationsMap.get(trainSet.stationFromId) ?? null;
    const stationTo = stationsMap.get(trainSet.stationToId) ?? null;

    return {
      ...trainSet,
      stationFrom,
      stationTo
    };
  });
}

export function transformTrainSetDetailResponse(
  response: TrainSetDetailResponseDTO
): TrainSetDetail {

  // Mapa stanic podle ID
  const stationsMap = indexById(response.extend?.stations);

  // Mapa typů zboží podle ID
  const cargoTypesMap = indexById(response.extend?.cargoTypes);

  // Všechny objednávky v detailu patří k tomuto vlaku – tabulka objednávek
  // pak u nich ukáže skutečné časy vlaku místo preferovaných.
  const trainSet: OrderTrainSet = {
    id: response.id,
    code: response.code,
    departureDate: response.departureDate,
    arrivalDate: response.arrivalDate,
  };

  // Transformace přiřazených objednávek
  const orders: TrainSetOrderDetail[] =
    response.orders.map(({order, user}) => ({
      ...order,
      user,
      trainSet,

      stationFrom: order.route?.stationFrom
        ? stationsMap.get(order.route.stationFrom) ?? null
        : null,

      stationTo: order.route?.stationTo
        ? stationsMap.get(order.route.stationTo) ?? null
        : null,

      cargoType: order.cargo
        ? cargoTypesMap.get(order.cargo.cargoTypeId) ?? null
        : null
    }));

  // Transformace souřadnic železniční trasy
  const routePoints = transformRoutePoints(
    response.route,
    response.extend?.railwayNodes
  );

  return {
    ...response,

    stationFrom: response.stationFromId
      ? stationsMap.get(response.stationFromId) ?? null
      : null,

    stationTo: response.stationToId
      ? stationsMap.get(response.stationToId) ?? null
      : null,

    locomotives: response.extend?.locomotives ?? [],
    wagons: response.extend?.wagons ?? [],
    orders,
    routePoints
  };
}
