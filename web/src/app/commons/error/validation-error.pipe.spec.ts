import { ValidationErrorPipe } from './validation-error.pipe';

describe('ValidationErrorPipe', () => {
  const pipe = new ValidationErrorPipe();

  it('bez chyb vrátí null', () => {
    expect(pipe.transform(null)).toBeNull();
    expect(pipe.transform({})).toBeNull();
  });

  it('vestavěné chyby Angularu převede na naše klíče a parametry', () => {
    expect(pipe.transform({ required: true })).toEqual({ key: 'validation.required' });
    expect(pipe.transform({ maxlength: { requiredLength: 100, actualLength: 120 } })).toEqual({
      key: 'validation.maxLength',
      params: { max: 100 },
    });
    expect(pipe.transform({ min: { min: 1, actual: 0 } })).toEqual({
      key: 'validation.min',
      params: { min: 1 },
    });
    expect(pipe.transform({ matDatepickerMin: { min: new Date(), actual: new Date() } })).toEqual({
      key: 'validation.dateTooEarly',
    });
  });

  it('vlastní chybu převede na klíč podle názvu a objekt předá jako parametry', () => {
    expect(pipe.transform({ sameStations: true })).toEqual({
      key: 'validation.sameStations',
      params: undefined,
    });
    expect(pipe.transform({ minDepartureDate: { days: 7 } })).toEqual({
      key: 'validation.minDepartureDate',
      params: { days: 7 },
    });
  });

  it('při více chybách zobrazí první', () => {
    expect(pipe.transform({ required: true, notBlank: true })).toEqual({
      key: 'validation.required',
    });
  });
});
