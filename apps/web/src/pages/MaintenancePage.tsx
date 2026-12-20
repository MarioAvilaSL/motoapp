import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ApiError } from '../api/client';
import {
  CATEGORY_LABELS, CONSUMABLE_LABELS, KIND_LABELS, STATE_LABELS, localToday,
  useDeletePlan, useDeleteRecord, useMaintenance, useSavePlan, useSaveRecord,
  type MaintenanceRecord, type Plan, type PlanStatus,
} from '../api/maintenance';
import { useMotorcycle } from '../api/motorcycles';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { TextArea, TextField } from '../components/Fields';
import {
  describeRemaining, emptyPart, emptyPlanForm, emptyRecordForm, fromPlan, fromRecord, toPlanPayload, toRecordPayload,
  validatePlan, validateRecord, type PlanErrors, type PlanForm, type RecordErrors, type RecordForm,
} from '../maintenanceForm';

const nf = new Intl.NumberFormat('es-EC', { maximumFractionDigits: 2 });
const money = new Intl.NumberFormat('es-EC', { style: 'currency', currency: 'USD' });
const dateFormat = (iso: string) => new Date(`${iso}T00:00:00`).toLocaleDateString('es-EC', { day: 'numeric', month: 'short', year: 'numeric' });
const UNIT_LABELS: Record<string, string> = { l: 'L', ml: 'ml', unit: 'u.' };

function Select({ label, value, onChange, children, error }: {
  label: string; value: string; onChange(v: string): void; children: React.ReactNode; error?: string;
}) {
  return (
    <div className="campo">
      <label>
        {label}
        <select value={value} onChange={(e) => onChange(e.target.value)}>{children}</select>
      </label>
      {error && <p className="campo-error">{error}</p>}
    </div>
  );
}

function saveError(error: unknown): { message?: string; fields: Record<string, string> } {
  if (error instanceof ApiError && error.errors.length > 0) {
    return { fields: Object.fromEntries(error.errors.map((e) => [e.field, e.message])) };
  }
  return { fields: {}, message: error instanceof ApiError ? error.message : 'No se pudo conectar con el servidor.' };
}

/* ───────── Formulario de plan ───────── */

function PlanFormPanel({ motoId, plan, onDone }: { motoId: string; plan?: Plan; onDone(): void }) {
  const save = useSavePlan(motoId, plan?.id);
  const [form, setForm] = useState<PlanForm>(plan ? fromPlan(plan) : emptyPlanForm);
  const [errors, setErrors] = useState<PlanErrors>({});
  const [message, setMessage] = useState<string>();
  const set = <K extends keyof PlanForm>(key: K) => (value: PlanForm[K]) => setForm((f) => ({ ...f, [key]: value }));

  function submit(event: FormEvent) {
    event.preventDefault();
    const found = validatePlan(form);
    setErrors(found);
    setMessage(undefined);
    if (Object.keys(found).length > 0) return;
    save.mutate(toPlanPayload(form), {
      onSuccess: onDone,
      onError: (e) => { const r = saveError(e); setErrors(r.fields as PlanErrors); setMessage(r.message); },
    });
  }

  return (
    <form className="tarjeta" onSubmit={submit} noValidate aria-label={plan ? 'Editar plan' : 'Nuevo plan'}>
      <h2>{plan ? 'Editar plan' : 'Nuevo plan de mantenimiento'}</h2>
      <TextField label="Nombre" value={form.name} onChange={(e) => set('name')(e.target.value)} error={errors.name} placeholder="Cambio de aceite" />
      <div className="dos-columnas">
        <Select label="Categoría" value={form.category} onChange={set('category')}>
          {Object.entries(CATEGORY_LABELS).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
        </Select>
        <Select label="Consumible (opcional)" value={form.consumableType} onChange={set('consumableType')}>
          <option value="">Ninguno</option>
          {Object.entries(CONSUMABLE_LABELS).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
        </Select>
      </div>
      <fieldset>
        <legend>¿Cuándo toca? (lo que ocurra primero)</legend>
        <div className="dos-columnas">
          <TextField label="Cada (km)" inputMode="decimal" value={form.everyKm} onChange={(e) => set('everyKm')(e.target.value)} error={errors.everyKm} />
          <TextField label="Cada (días)" inputMode="numeric" value={form.everyDays} onChange={(e) => set('everyDays')(e.target.value)} error={errors.everyDays} />
        </div>
        <TextField label="O en una fecha fija" type="date" value={form.dueOn} onChange={(e) => set('dueOn')(e.target.value)} error={errors.dueOn} />
        <div className="dos-columnas">
          <TextField label="Avisar con (km)" inputMode="decimal" value={form.warnKm} onChange={(e) => set('warnKm')(e.target.value)} error={errors.warnKm} />
          <TextField label="Avisar con (días)" inputMode="numeric" value={form.warnDays} onChange={(e) => set('warnDays')(e.target.value)} error={errors.warnDays} />
        </div>
      </fieldset>
      <TextArea label="Descripción (opcional)" rows={2} value={form.description} onChange={(e) => set('description')(e.target.value)} error={errors.description} />
      <label className="casilla">
        <input type="checkbox" checked={form.active} onChange={(e) => set('active')(e.target.checked)} /> Plan activo
      </label>
      {message && <p className="campo-error" role="alert">{message}</p>}
      <div className="acciones">
        <button type="button" className="btn btn-secundario" onClick={onDone}>Cancelar</button>
        <button type="submit" className="btn" disabled={save.isPending}>{save.isPending ? 'Guardando…' : 'Guardar plan'}</button>
      </div>
    </form>
  );
}

/* ───────── Formulario de registro con piezas ───────── */

function RecordFormPanel({ motoId, plans, currentKm, record, presetPlanId, onDone }: {
  motoId: string; plans: Plan[]; currentKm: number; record?: MaintenanceRecord; presetPlanId?: string; onDone(): void;
}) {
  const save = useSaveRecord(motoId, record?.id);
  const [form, setForm] = useState<RecordForm>(() => {
    if (record) return fromRecord(record);
    const base = emptyRecordForm(localToday(), String(currentKm));
    const plan = plans.find((p) => p.id === presetPlanId);
    return plan
      ? { ...base, planId: plan.id, kind: plan.consumableType ? 'consumable_change' : 'routine', workDone: plan.name }
      : base;
  });
  const [errors, setErrors] = useState<RecordErrors>({});
  const [message, setMessage] = useState<string>();
  const set = <K extends keyof RecordForm>(key: K) => (value: RecordForm[K]) => setForm((f) => ({ ...f, [key]: value }));
  const setPart = (i: number, key: string, value: string) =>
    setForm((f) => ({ ...f, parts: f.parts.map((p, j) => (j === i ? { ...p, [key]: value } : p)) }));

  function submit(event: FormEvent) {
    event.preventDefault();
    const found = validateRecord(form);
    setErrors(found);
    setMessage(undefined);
    if (Object.keys(found).length > 0) return;
    save.mutate(toRecordPayload(form), {
      onSuccess: onDone,
      onError: (e) => { const r = saveError(e); setErrors(r.fields as RecordErrors); setMessage(r.message); },
    });
  }

  return (
    <form className="tarjeta" onSubmit={submit} noValidate aria-label={record ? 'Editar mantenimiento' : 'Registrar mantenimiento'}>
      <h2>{record ? 'Editar mantenimiento' : 'Registrar mantenimiento'}</h2>
      <div className="dos-columnas">
        <TextField label="Fecha" type="date" value={form.performedOn} onChange={(e) => set('performedOn')(e.target.value)} error={errors.performedOn} />
        <TextField label="Kilometraje (km)" inputMode="decimal" value={form.odometerKm} onChange={(e) => set('odometerKm')(e.target.value)} error={errors.odometerKm}
          hint={record ? undefined : 'Si es mayor al actual, se actualiza el de la moto.'} />
      </div>
      <div className="dos-columnas">
        <Select label="Tipo" value={form.kind} onChange={(v) => set('kind')(v as RecordForm['kind'])}>
          {Object.entries(KIND_LABELS).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
        </Select>
        <Select label="Plan que cumple (opcional)" value={form.planId} onChange={set('planId')} error={errors.planId}>
          <option value="">Ninguno</option>
          {plans.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
        </Select>
      </div>
      <TextField label="Costo total (USD)" inputMode="decimal" value={form.cost} onChange={(e) => set('cost')(e.target.value)} error={errors.cost}
        hint="Es el costo que cuenta en las estadísticas; el de cada pieza es solo informativo." />
      <TextArea label="Trabajo realizado" rows={2} value={form.workDone} onChange={(e) => set('workDone')(e.target.value)} error={errors.workDone} />
      <TextArea label="Problema detectado (opcional)" rows={2} value={form.problem} onChange={(e) => set('problem')(e.target.value)} error={errors.problem} />

      <fieldset>
        <legend>Piezas y consumibles</legend>
        {form.parts.length === 0 && <p className="suave">Sin piezas. Agrega aceite, filtros, bujías…</p>}
        {form.parts.map((part, i) => (
          <div className="pieza" key={part.id ?? i} role="group" aria-label={`Pieza ${i + 1}`}>
            <div className="dos-columnas">
              <TextField label="Nombre" value={part.name} onChange={(e) => setPart(i, 'name', e.target.value)} />
              <TextField label="Marca" value={part.brand} onChange={(e) => setPart(i, 'brand', e.target.value)} />
            </div>
            <div className="dos-columnas">
              <Select label="Tipo" value={part.kind} onChange={(v) => setPart(i, 'kind', v)}>
                <option value="consumable">Consumible</option>
                <option value="part">Repuesto</option>
              </Select>
              <TextField label="Viscosidad" placeholder="10W-40" value={part.viscosity} onChange={(e) => setPart(i, 'viscosity', e.target.value)} />
            </div>
            <div className="dos-columnas">
              <Select label="Aceite" value={part.oilType} onChange={(v) => setPart(i, 'oilType', v)}>
                <option value="">No aplica</option>
                <option value="mineral">Mineral</option>
                <option value="semi_synthetic">Semisintético</option>
                <option value="synthetic">Sintético</option>
              </Select>
              <Select label="Unidad" value={part.unit} onChange={(v) => setPart(i, 'unit', v)}>
                <option value="">—</option>
                <option value="l">Litros</option>
                <option value="ml">Mililitros</option>
                <option value="unit">Unidades</option>
              </Select>
            </div>
            <div className="dos-columnas">
              <TextField label="Cantidad" inputMode="decimal" value={part.quantity} onChange={(e) => setPart(i, 'quantity', e.target.value)} />
              <TextField label="Costo (USD)" inputMode="decimal" value={part.cost} onChange={(e) => setPart(i, 'cost', e.target.value)} />
            </div>
            {errors.parts?.[i] && <p className="campo-error" role="alert">{errors.parts[i]}</p>}
            <button type="button" className="btn btn-texto-peligro" onClick={() => setForm((f) => ({ ...f, parts: f.parts.filter((_, j) => j !== i) }))}>
              Quitar pieza {i + 1}
            </button>
          </div>
        ))}
        <button type="button" className="btn btn-secundario" onClick={() => setForm((f) => ({ ...f, parts: [...f.parts, emptyPart()] }))}>
          Agregar pieza
        </button>
      </fieldset>

      <TextArea label="Notas (opcional)" rows={2} value={form.notes} onChange={(e) => set('notes')(e.target.value)} error={errors.notes} />
      {message && <p className="campo-error" role="alert">{message}</p>}
      <div className="acciones">
        <button type="button" className="btn btn-secundario" onClick={onDone}>Cancelar</button>
        <button type="submit" className="btn" disabled={save.isPending}>{save.isPending ? 'Guardando…' : 'Guardar mantenimiento'}</button>
      </div>
    </form>
  );
}

/* ───────── Tarjetas ───────── */

function PlanCard({ plan, status, onDone, onEdit, onDelete }: {
  plan: Plan; status?: PlanStatus; onDone(): void; onEdit(): void; onDelete(): void;
}) {
  const state = status?.state ?? 'ok';
  const rules = [
    plan.everyKm !== null && `cada ${nf.format(plan.everyKm)} km`,
    plan.everyDays !== null && `cada ${plan.everyDays} días`,
    plan.dueOn && `el ${dateFormat(plan.dueOn)}`,
  ].filter(Boolean).join(' · ');
  return (
    <li className={`tarjeta plan plan-${state}`}>
      <div className="moto-cabecera">
        <h3>{plan.name}</h3>
        <span className={`insignia insignia-${state}`}>{STATE_LABELS[state]}</span>
      </div>
      <p className="suave">{CATEGORY_LABELS[plan.category] ?? plan.category} · {rules}</p>
      {status && (
        <p><strong>{describeRemaining(status)}</strong>
          {status.dueKm !== null && <span className="suave"> · próximo a los {nf.format(status.dueKm)} km</span>}
          {status.dueOn && <span className="suave"> · {dateFormat(status.dueOn)}</span>}
        </p>
      )}
      <div className="acciones">
        <button type="button" className="btn" onClick={onDone}>Registrar</button>
        <button type="button" className="btn btn-secundario" onClick={onEdit}>Editar</button>
        <button type="button" className="btn btn-texto-peligro" onClick={onDelete}>Eliminar</button>
      </div>
    </li>
  );
}

function RecordItem({ record, planName, onEdit, onDelete }: {
  record: MaintenanceRecord; planName?: string; onEdit(): void; onDelete(): void;
}) {
  return (
    <li className="tarjeta registro">
      <div className="moto-cabecera">
        <h3>{dateFormat(record.performedOn)} · {nf.format(record.odometerKm)} km</h3>
        {record.cost !== null && <strong>{money.format(record.cost)}</strong>}
      </div>
      <p className="suave">{KIND_LABELS[record.kind]}{planName && ` · ${planName}`}</p>
      {record.workDone && <p>{record.workDone}</p>}
      {record.problem && <p><strong>Problema:</strong> {record.problem}</p>}
      {record.parts.length > 0 && (
        <ul className="piezas">
          {record.parts.map((p) => (
            <li key={p.id}>
              {[p.brand, p.name, p.viscosity].filter(Boolean).join(' ')}
              {p.quantity !== null && ` · ${nf.format(p.quantity)} ${p.unit ? UNIT_LABELS[p.unit] : ''}`.trimEnd()}
            </li>
          ))}
        </ul>
      )}
      {record.notes && <p className="suave">{record.notes}</p>}
      <div className="acciones">
        <button type="button" className="btn btn-secundario" onClick={onEdit}>Editar</button>
        <button type="button" className="btn btn-texto-peligro" onClick={onDelete}>Eliminar</button>
      </div>
    </li>
  );
}

/* ───────── Página ───────── */

type Panel =
  | { type: 'plan'; plan?: Plan }
  | { type: 'record'; record?: MaintenanceRecord; planId?: string };

export function MaintenancePage() {
  const { id } = useParams();
  const moto = useMotorcycle(id);
  const view = useMaintenance(id);
  const removePlan = useDeletePlan(id ?? '');
  const removeRecord = useDeleteRecord(id ?? '');
  const [panel, setPanel] = useState<Panel | null>(null);
  const [toDelete, setToDelete] = useState<{ type: 'plan'; item: Plan } | { type: 'record'; item: MaintenanceRecord } | null>(null);

  if (moto.error || view.error) {
    const missing = [moto.error, view.error].some((e) => e instanceof ApiError && e.status === 404);
    return (
      <section className="tarjeta" role="alert">
        <h1>{missing ? 'No encontramos esa moto' : 'No se pudo cargar el mantenimiento'}</h1>
        <Link to="/" className="btn">Volver a mis motos</Link>
      </section>
    );
  }
  if (!moto.data || !view.data) return <p className="suave" role="status">Cargando mantenimiento…</p>;

  const { plans, records, status } = view.data;
  const statusOf = new Map(status.map((s) => [s.planId, s]));
  const planName = new Map(plans.map((p) => [p.id, p.name]));
  const close = () => setPanel(null);
  const order = { overdue: 0, upcoming: 1, ok: 2, inactive: 3 } as const;
  const sorted = [...plans].sort((a, b) => order[statusOf.get(a.id)?.state ?? 'ok'] - order[statusOf.get(b.id)?.state ?? 'ok'] || a.name.localeCompare(b.name));

  function confirmDelete() {
    if (!toDelete) return;
    const mutation = toDelete.type === 'plan' ? removePlan : removeRecord;
    mutation.mutate(toDelete.item.id, {
      onSuccess: () => setToDelete(null),
      onError: (e) => { if (e instanceof ApiError && e.status === 404) setToDelete(null); },
    });
  }
  const deleting = toDelete?.type === 'plan' ? removePlan : removeRecord;

  return (
    <>
      <div className="encabezado">
        <div>
          <h1>Mantenimiento</h1>
          <p className="suave">{moto.data.name} · {nf.format(moto.data.currentKm)} km</p>
        </div>
        <Link to="/" className="btn btn-secundario">Mis motos</Link>
      </div>

      {panel?.type === 'plan' && <PlanFormPanel key={panel.plan?.id ?? 'nuevo'} motoId={moto.data.id} plan={panel.plan} onDone={close} />}
      {panel?.type === 'record' && (
        <RecordFormPanel key={panel.record?.id ?? `nuevo-${panel.planId ?? ''}`} motoId={moto.data.id} plans={plans}
          currentKm={moto.data.currentKm} record={panel.record} presetPlanId={panel.planId} onDone={close} />
      )}

      {!panel && (
        <div className="acciones izquierda">
          <button type="button" className="btn" onClick={() => setPanel({ type: 'record' })}>Registrar mantenimiento</button>
          <button type="button" className="btn btn-secundario" onClick={() => setPanel({ type: 'plan' })}>Nuevo plan</button>
        </div>
      )}

      <h2>Planes</h2>
      {plans.length === 0 ? (
        <section className="tarjeta vacio">
          <p className="suave">Aún no hay planes. Crea uno (por ejemplo, cambio de aceite cada 3000 km o 6 meses) y la app te dirá cuándo toca.</p>
        </section>
      ) : (
        <ul className="rejilla">
          {sorted.map((plan) => (
            <PlanCard key={plan.id} plan={plan} status={statusOf.get(plan.id)}
              onDone={() => setPanel({ type: 'record', planId: plan.id })}
              onEdit={() => setPanel({ type: 'plan', plan })}
              onDelete={() => { removePlan.reset(); setToDelete({ type: 'plan', item: plan }); }} />
          ))}
        </ul>
      )}

      <h2>Historial</h2>
      {records.length === 0 ? (
        <section className="tarjeta vacio"><p className="suave">Todavía no has registrado mantenimientos.</p></section>
      ) : (
        <ul className="lista-registros">
          {records.map((record) => (
            <RecordItem key={record.id} record={record} planName={record.planId ? planName.get(record.planId) : undefined}
              onEdit={() => setPanel({ type: 'record', record })}
              onDelete={() => { removeRecord.reset(); setToDelete({ type: 'record', item: record }); }} />
          ))}
        </ul>
      )}

      <ConfirmDialog
        open={toDelete !== null}
        title={toDelete?.type === 'plan' ? '¿Eliminar este plan?' : '¿Eliminar este mantenimiento?'}
        confirmLabel="Eliminar"
        busy={deleting.isPending}
        error={deleting.error && !(deleting.error instanceof ApiError && deleting.error.status === 404) ? 'No se pudo eliminar. Inténtalo de nuevo.' : undefined}
        onConfirm={confirmDelete}
        onCancel={() => setToDelete(null)}
      >
        {toDelete?.type === 'plan'
          ? <p>Se eliminará el plan <strong>{toDelete.item.name}</strong>. Los mantenimientos ya registrados se conservan.</p>
          : toDelete && <p>Se eliminará el mantenimiento del <strong>{dateFormat(toDelete.item.performedOn)}</strong> con sus piezas.</p>}
      </ConfirmDialog>
    </>
  );
}
