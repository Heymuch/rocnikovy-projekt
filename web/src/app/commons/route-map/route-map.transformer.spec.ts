import { transformRoutePoints } from './route-map.transformer';
import { RailwayNodeDTO } from './route-map.model';

describe('transformRoutePoints', () => {
  const nodes: RailwayNodeDTO[] = [
    { id: 'pardubice', latitude: 50.03, longitude: 15.76 },
    { id: 'chrudim', latitude: 49.95, longitude: 15.79 },
    { id: 'hlinsko', latitude: 49.76, longitude: 15.9 },
  ];

  it('převede ID uzlů na souřadnice ve stejném pořadí jako trasa', () => {
    expect(transformRoutePoints(['hlinsko', 'pardubice'], nodes)).toEqual([
      { latitude: 49.76, longitude: 15.9 },
      { latitude: 50.03, longitude: 15.76 },
    ]);
  });

  it('bez trasy nebo bez uzlů vrátí prázdný seznam', () => {
    expect(transformRoutePoints(null, nodes)).toEqual([]);
    expect(transformRoutePoints([], nodes)).toEqual([]);
    expect(transformRoutePoints(['pardubice'], null)).toEqual([]);
    expect(transformRoutePoints(['pardubice'], [])).toEqual([]);
  });

  it('chybějící uzel zahodí celou trasu (neúplnou trasu na mapě nekreslíme)', () => {
    expect(transformRoutePoints(['pardubice', 'neexistuje', 'hlinsko'], nodes)).toEqual([]);
  });

  it('neplatné souřadnice zahodí celou trasu', () => {
    const invalid: RailwayNodeDTO[] = [
      ...nodes,
      { id: 'mimo-rozsah', latitude: 95, longitude: 15 },
      { id: 'nan', latitude: Number.NaN, longitude: 15 },
    ];

    expect(transformRoutePoints(['pardubice', 'mimo-rozsah'], invalid)).toEqual([]);
    expect(transformRoutePoints(['pardubice', 'nan'], invalid)).toEqual([]);
  });
});
