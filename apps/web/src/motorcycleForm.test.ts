import { describe, expect, it } from 'vitest';
import type { Motorcycle } from './api/motorcycles';
import { emptyForm, fromMotorcycle, parseNumber, toPayload, validate } from './motorcycleForm';

const valid = { ...emptyForm, name: 'Mi moto', brand: 'Yamaha', model: 'MT-03' };

describe('validate', () => {
  it('acepta los datos mínimos', () => {
    expect(validate(valid)).toEqual({});
  });

  it('exige nombre, marca, modelo y kilometraje inicial', () => {
    const errors = validate({ ...emptyForm, initialKm: '' });
    expect(Object.keys(errors).sort()).toEqual(['brand', 'initialKm', 'model', 'name']);
  });

  it('trata los espacios como vacío', () => {
    expect(validate({ ...valid, name: '   ' }).name).toBeDefined();
  });

  it.each([
    ['year', '1800'], ['year', '2024.5'], ['year', 'abc'],
    ['engineCc', '0'], ['engineCc', '1.5'],
    ['initialKm', '-1'], ['initialKm', 'mucho'],
    ['oilCapacityL', '0'], ['oilCapacityL', '100'],
  ] as const)('rechaza %s = %s', (key, value) => {
    expect(validate({ ...valid, [key]: value })[key]).toBeDefined();
  });

  it('acepta coma decimal', () => {
    expect(validate({ ...valid, oilCapacityL: '1,9', initialKm: '12,5' })).toEqual({});
  });
});

describe('kilometraje actual', () => {
  it('vacío es válido y se envía igual al inicial', () => {
    expect(validate({ ...valid, initialKm: '300' })).toEqual({});
    expect(toPayload({ ...valid, initialKm: '300' }).currentKm).toBe(300);
  });

  it('no puede ser menor que el inicial', () => {
    expect(validate({ ...valid, initialKm: '300', currentKm: '299' }).currentKm).toBeDefined();
    expect(validate({ ...valid, initialKm: '300', currentKm: '300' }).currentKm).toBeUndefined();
  });

  it('rechaza texto o negativos', () => {
    expect(validate({ ...valid, currentKm: 'x' }).currentKm).toBeDefined();
    expect(validate({ ...valid, currentKm: '-5' }).currentKm).toBeDefined();
  });
});

describe('toPayload', () => {
  it('convierte textos vacíos en null y los números en números', () => {
    expect(toPayload({ ...valid, year: '2024', engineCc: '321', oilCapacityL: '1,9', initialKm: '1500,5', plate: ' abc ' })).toEqual({
      name: 'Mi moto', brand: 'Yamaha', model: 'MT-03', year: 2024, engineCc: 321, plate: 'abc',
      acquiredOn: null, initialKm: 1500.5, currentKm: 1500.5, recommendedOil: null, oilCapacityL: 1.9, notes: null,
    });
  });
});

describe('fromMotorcycle', () => {
  it('ida y vuelta sin perder datos', () => {
    const moto: Motorcycle = {
      id: 'x', version: 4, name: 'N', brand: 'B', model: 'M', year: 2020, engineCc: 250, plate: 'AB-1',
      acquiredOn: '2026-11-20', initialKm: 10.5, currentKm: 42, recommendedOil: '10W-40', oilCapacityL: 1.2, notes: 'ok',
    };
    const { id, version, ...fields } = moto;
    expect(id && version).toBeTruthy();
    expect(toPayload(fromMotorcycle(moto))).toEqual(fields);
  });
});

describe('parseNumber', () => {
  it('distingue vacío de texto no numérico', () => {
    expect(parseNumber('')).toBeNull();
    expect(parseNumber('  ')).toBeNull();
    expect(Number.isNaN(parseNumber('x'))).toBe(true);
    expect(parseNumber('3,5')).toBe(3.5);
  });
});
