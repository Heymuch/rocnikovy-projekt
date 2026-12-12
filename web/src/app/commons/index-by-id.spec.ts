import { indexById } from './index-by-id';

describe('indexById', () => {
  it('dohledá záznam podle id (řetězcové i číselné)', () => {
    const stations = indexById([
      { id: 's1', name: 'A' },
      { id: 's2', name: 'B' },
    ]);
    const cargoTypes = indexById([{ id: 1, name: 'Dřevo' }]);

    expect(stations.get('s2')?.name).toBe('B');
    expect(cargoTypes.get(1)?.name).toBe('Dřevo');
    expect(stations.get('x')).toBeUndefined();
  });

  it('chybějící seznam dává prázdnou mapu', () => {
    expect(indexById(undefined).size).toBe(0);
    expect(indexById(null).size).toBe(0);
  });
});
