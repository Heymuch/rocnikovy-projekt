export enum TrainStatus {
  UPCOMING = 'UPCOMING',
  DEPARTED = 'DEPARTED',
}

export function getTrainStatus(train: { departureDate: Date | string }): TrainStatus {
  return new Date(train.departureDate).getTime() <= Date.now()
    ? TrainStatus.DEPARTED
    : TrainStatus.UPCOMING;
}
