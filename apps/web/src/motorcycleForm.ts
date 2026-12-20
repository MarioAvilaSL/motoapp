import type { Motorcycle, MotorcyclePayload } from './api/motorcycles';

/** Todo el formulario se maneja como texto; se convierte a números solo al enviar. */
export interface MotorcycleForm {
  name: string;
  brand: string;
  model: string;
  year: string;
  engineCc: string;
  plate: string;
  acquiredOn: string;
  initialKm: string;
  currentKm: string;
  recommendedOil: string;
  oilCapacityL: string;
  notes: string;
}

export type FormErrors = Partial<Record<keyof MotorcycleForm, string>>;

export const emptyForm: MotorcycleForm = {
  name: '',
  brand: '',
  model: '',
  year: '',
  engineCc: '',
  plate: '',
  acquiredOn: '',
  initialKm: '0',
  currentKm: '',
  recommendedOil: '',
  oilCapacityL: '',
  notes: '',
};

const text = (value: string | number | null) => (value === null ? '' : String(value));

export function fromMotorcycle(moto: Motorcycle): MotorcycleForm {
  return {
    name: moto.name,
    brand: moto.brand,
    model: moto.model,
    year: text(moto.year),
    engineCc: text(moto.engineCc),
    plate: text(moto.plate),
    acquiredOn: text(moto.acquiredOn),
    initialKm: text(moto.initialKm),
    currentKm: text(moto.currentKm),
    recommendedOil: text(moto.recommendedOil),
    oilCapacityL: text(moto.oilCapacityL),
    notes: text(moto.notes),
  };
}

/** Número tolerante a la coma decimal ("1,9"). Vacío da null; texto no numérico da NaN. */
export function parseNumber(value: string): number | null {
  const clean = value.trim().replace(',', '.');
  return clean === '' ? null : Number(clean);
}

const empty = (value: string) => value.trim() === '';

export function validate(form: MotorcycleForm): FormErrors {
  const errors: FormErrors = {};
  const required = (key: 'name' | 'brand' | 'model', label: string, max: number) => {
    if (empty(form[key])) errors[key] = `${label} es obligatorio`;
    else if (form[key].trim().length > max) errors[key] = `Máximo ${max} caracteres`;
  };
  required('name', 'El nombre', 80);
  required('brand', 'La marca', 60);
  required('model', 'El modelo', 60);

  const number = (key: 'year' | 'engineCc' | 'initialKm' | 'currentKm' | 'oilCapacityL', test: (n: number) => boolean, message: string) => {
    const n = parseNumber(form[key]);
    if (n !== null && (Number.isNaN(n) || !test(n))) errors[key] = message;
  };
  number('year', (n) => Number.isInteger(n) && n >= 1885 && n <= 2100, 'Año entre 1885 y 2100');
  number('engineCc', (n) => Number.isInteger(n) && n >= 1 && n <= 10000, 'Cilindraje entre 1 y 10000 cc');
  number('initialKm', (n) => n >= 0 && n <= 9_999_999, 'Kilometraje entre 0 y 9 999 999');
  number('currentKm', (n) => n >= 0 && n <= 9_999_999, 'Kilometraje entre 0 y 9 999 999');
  number('oilCapacityL', (n) => n > 0 && n <= 99, 'Capacidad entre 0 y 99 litros');
  if (empty(form.initialKm)) errors.initialKm = 'Indica el kilometraje inicial (0 si es nueva)';
  const initial = parseNumber(form.initialKm);
  const current = parseNumber(form.currentKm);
  if (!errors.currentKm && !errors.initialKm && initial !== null && current !== null && current < initial) {
    errors.currentKm = 'No puede ser menor que el kilometraje inicial';
  }
  if (form.plate.trim().length > 20) errors.plate = 'Máximo 20 caracteres';
  if (form.recommendedOil.trim().length > 80) errors.recommendedOil = 'Máximo 80 caracteres';
  if (form.notes.trim().length > 2000) errors.notes = 'Máximo 2000 caracteres';
  return errors;
}

/** Convierte el formulario ya validado en lo que espera la API. */
export function toPayload(form: MotorcycleForm): MotorcyclePayload {
  const orNull = (value: string) => (empty(value) ? null : value.trim());
  return {
    name: form.name.trim(),
    brand: form.brand.trim(),
    model: form.model.trim(),
    year: parseNumber(form.year),
    engineCc: parseNumber(form.engineCc),
    plate: orNull(form.plate),
    acquiredOn: orNull(form.acquiredOn),
    initialKm: parseNumber(form.initialKm) ?? 0,
    // Vacío (moto nueva) = igual al inicial.
    currentKm: parseNumber(form.currentKm) ?? parseNumber(form.initialKm) ?? 0,
    recommendedOil: orNull(form.recommendedOil),
    oilCapacityL: parseNumber(form.oilCapacityL),
    notes: orNull(form.notes),
  };
}
