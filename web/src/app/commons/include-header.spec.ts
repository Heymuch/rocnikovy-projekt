import { includeHeaders } from './include-header';

describe('includeHeaders', () => {
  it('spojí rozšíření do jedné hlavičky X-Include', () => {
    const headers = includeHeaders(['trainSet', 'cargoType', 'station']);

    expect(headers.get('X-Include')).toBe('trainSet,cargoType,station');
  });

  it('bez rozšíření hlavičku nepošle', () => {
    expect(includeHeaders([]).has('X-Include')).toBe(false);
  });
});
