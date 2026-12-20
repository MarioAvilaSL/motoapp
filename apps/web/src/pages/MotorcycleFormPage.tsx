import { useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ApiError } from '../api/client';
import {
  useCreateMotorcycle, useMotorcycle, useUpdateMotorcycle, type Motorcycle,
} from '../api/motorcycles';
import { TextArea, TextField } from '../components/Fields';
import {
  emptyForm, fromMotorcycle, toPayload, validate, type FormErrors, type MotorcycleForm,
} from '../motorcycleForm';

interface ViewProps {
  moto?: Motorcycle;
}

function MotorcycleFormView({ moto }: ViewProps) {
  const navigate = useNavigate();
  const create = useCreateMotorcycle();
  const update = useUpdateMotorcycle(moto?.id ?? '');
  const [form, setForm] = useState<MotorcycleForm>(moto ? fromMotorcycle(moto) : emptyForm);
  const [version, setVersion] = useState(moto?.version ?? 0);
  const [errors, setErrors] = useState<FormErrors>({});
  const [message, setMessage] = useState<string>();
  const [conflict, setConflict] = useState<Motorcycle>();
  const busy = create.isPending || update.isPending;

  const set = (key: keyof MotorcycleForm) =>
    (event: { target: { value: string } }) => setForm((f) => ({ ...f, [key]: event.target.value }));

  function fail(error: unknown) {
    if (error instanceof ApiError && error.code === 'version_conflict') {
      setConflict(error.current as Motorcycle);
    } else if (error instanceof ApiError && error.code === 'plate_in_use') {
      setErrors({ plate: error.message });
    } else if (error instanceof ApiError && error.errors.length > 0) {
      setErrors(Object.fromEntries(error.errors.map((e) => [e.field, e.message])));
    } else {
      setMessage(error instanceof ApiError ? error.message : 'No se pudo conectar con el servidor.');
    }
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    setMessage(undefined);
    setConflict(undefined);
    const found = validate(form);
    setErrors(found);
    if (Object.keys(found).length > 0) return;

    const options = { onSuccess: () => navigate('/'), onError: fail };
    if (moto) update.mutate({ ...toPayload(form), version }, options);
    else create.mutate(toPayload(form), options);
  }

  function useServerVersion() {
    if (!conflict) return;
    setForm(fromMotorcycle(conflict));
    setVersion(conflict.version);
    setConflict(undefined);
    setErrors({});
  }

  return (
    <form className="tarjeta" onSubmit={submit} noValidate>
      <h1>{moto ? 'Editar moto' : 'Agregar moto'}</h1>

      {conflict && (
        <div className="aviso" role="alert">
          <p>Esta moto se modificó en otro lugar mientras la editabas. Tus cambios no se guardaron.</p>
          <button type="button" className="btn btn-secundario" onClick={useServerVersion}>
            Cargar los datos actuales
          </button>
        </div>
      )}

      <fieldset>
        <legend>Identificación</legend>
        <TextField label="Nombre de la moto" required maxLength={80} value={form.name} onChange={set('name')}
          error={errors.name} hint="Como quieras llamarla: «La negra», «Moto de trabajo»…" />
        <div className="dos-columnas">
          <TextField label="Marca" required maxLength={60} value={form.brand} onChange={set('brand')} error={errors.brand} />
          <TextField label="Modelo" required maxLength={60} value={form.model} onChange={set('model')} error={errors.model} />
        </div>
        <div className="dos-columnas">
          <TextField label="Año de fabricación" inputMode="numeric" value={form.year} onChange={set('year')} error={errors.year} />
          <TextField label="Cilindraje (cc)" inputMode="numeric" value={form.engineCc} onChange={set('engineCc')} error={errors.engineCc} />
        </div>
        <div className="dos-columnas">
          <TextField label="Placa (opcional)" maxLength={20} value={form.plate} onChange={set('plate')} error={errors.plate} />
          <TextField label="Fecha de adquisición" type="date" value={form.acquiredOn} onChange={set('acquiredOn')} error={errors.acquiredOn} />
        </div>
      </fieldset>

      <fieldset>
        <legend>Kilometraje y aceite</legend>
        <div className="dos-columnas">
          <TextField label="Kilometraje inicial (km)" required inputMode="decimal" value={form.initialKm}
            onChange={set('initialKm')} error={errors.initialKm} hint="Lo que marcaba el odómetro al comprarla" />
          <TextField label="Kilometraje actual (km)" inputMode="decimal" value={form.currentKm}
            onChange={set('currentKm')} error={errors.currentKm}
            hint="Si lo dejas vacío, es igual al inicial. Nunca puede bajar" />
        </div>
        <div className="dos-columnas">
          <TextField label="Aceite recomendado" maxLength={80} value={form.recommendedOil} onChange={set('recommendedOil')}
            error={errors.recommendedOil} hint="Ej.: 10W-40 semisintético" />
          <TextField label="Capacidad de aceite (L)" inputMode="decimal" value={form.oilCapacityL}
            onChange={set('oilCapacityL')} error={errors.oilCapacityL} />
        </div>
      </fieldset>

      <TextArea label="Observaciones" maxLength={2000} value={form.notes} onChange={set('notes')} error={errors.notes} />

      {message && <p className="campo-error" role="alert">{message}</p>}
      {Object.keys(errors).length > 0 && <p className="campo-error" role="alert">Revisa los campos marcados.</p>}

      <div className="acciones">
        <Link to="/" className="btn btn-secundario">Cancelar</Link>
        <button type="submit" className="btn" disabled={busy}>{busy ? 'Guardando…' : 'Guardar'}</button>
      </div>
    </form>
  );
}

export function MotorcycleFormPage() {
  const { id } = useParams();
  const { data, error, isPending } = useMotorcycle(id);

  if (!id) return <MotorcycleFormView />;
  if (isPending) return <p className="suave" role="status">Cargando…</p>;
  if (error || !data) {
    return (
      <section className="tarjeta">
        <h1>No se encontró la moto</h1>
        <p className="suave">Puede que ya la hayas eliminado.</p>
        <Link to="/" className="btn">Volver a mis motos</Link>
      </section>
    );
  }
  // La clave reinicia el formulario si la moto cambia de versión.
  return <MotorcycleFormView key={`${data.id}-${data.version}`} moto={data} />;
}
