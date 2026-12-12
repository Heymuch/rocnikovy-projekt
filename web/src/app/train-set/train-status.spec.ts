import { getTrainStatus, TrainStatus } from './train-status';

describe('getTrainStatus', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-10T12:00:00Z'));
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('vlak s odjezdem v budoucnu je nadcházející', () => {
    expect(getTrainStatus({ departureDate: '2026-12-10T12:00:01Z' })).toBe(TrainStatus.UPCOMING);
  });

  it('vlak s odjezdem v minulosti nebo právě teď už odjel', () => {
    expect(getTrainStatus({ departureDate: '2026-12-10T11:59:59Z' })).toBe(TrainStatus.DEPARTED);
    expect(getTrainStatus({ departureDate: new Date('2026-12-10T12:00:00Z') })).toBe(
      TrainStatus.DEPARTED,
    );
  });
});
