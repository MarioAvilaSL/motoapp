import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ApiError } from '../api/client';
import { useDeleteMotorcycle, useMotorcycles, type Motorcycle } from '../api/motorcycles';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { Rueda } from '../components/Marca';

const kmFormat = new Intl.NumberFormat('es-EC', { maximumFractionDigits: 2 });

function describe(moto: Motorcycle): string {
  return [moto.brand + ' ' + moto.model, moto.year, moto.engineCc ? `${moto.engineCc} cc` : null]
    .filter(Boolean)
    .join(' · ');
}

function MotorcycleCard({ moto, onDelete }: { moto: Motorcycle; onDelete(): void }) {
  return (
    <li className="tarjeta moto">
      <div className="moto-cabecera">
        <h2>{moto.name}</h2>
        {moto.plate && <span className="placa" aria-label={`Placa ${moto.plate}`}>{moto.plate}</span>}
      </div>
      <p className="suave">{describe(moto)}</p>
      <dl className="datos">
        <div><dt>Km actual</dt><dd>{kmFormat.format(moto.currentKm)} km</dd></div>
        <div><dt>Km inicial</dt><dd>{kmFormat.format(moto.initialKm)} km</dd></div>
        {moto.recommendedOil && <div><dt>Aceite</dt><dd>{moto.recommendedOil}</dd></div>}
        {moto.oilCapacityL !== null && <div><dt>Capacidad</dt><dd>{kmFormat.format(moto.oilCapacityL)} L</dd></div>}
      </dl>
      <div className="acciones">
        <Link to={`/motos/${moto.id}/mantenimiento`} className="btn">Mantenimiento</Link>
        <Link to={`/motos/${moto.id}`} className="btn btn-secundario">Editar</Link>
        <button type="button" className="btn btn-texto-peligro" onClick={onDelete}>Eliminar</button>
      </div>
    </li>
  );
}

export function MotorcyclesPage() {
  const { data, error, isPending, refetch } = useMotorcycles();
  const remove = useDeleteMotorcycle();
  const [toDelete, setToDelete] = useState<Motorcycle | null>(null);

  function confirmDelete() {
    if (!toDelete) return;
    remove.mutate(toDelete.id, {
      onSuccess: () => setToDelete(null),
      // Si ya no existía (por ejemplo, la borraste desde otro lado), basta con cerrar el diálogo.
      onError: (e) => { if (e instanceof ApiError && e.status === 404) setToDelete(null); },
    });
  }

  return (
    <>
      <div className="encabezado">
        <h1>Mis motos</h1>
        <Link to="/motos/nueva" className="btn">Agregar moto</Link>
      </div>

      {isPending && <p className="suave" role="status">Cargando tus motos…</p>}
      {error && (
        <section className="tarjeta" role="alert">
          <p className="campo-error">No se pudieron cargar las motos.</p>
          <button type="button" className="btn btn-secundario" onClick={() => void refetch()}>Reintentar</button>
        </section>
      )}
      {data && data.length === 0 && (
        <section className="tarjeta vacio">
          <Rueda size={56} />
          <h2>Aún no tienes motos</h2>
          <p className="suave">Registra tu primera moto para empezar a llevar su control.</p>
          <Link to="/motos/nueva" className="btn">Agregar mi primera moto</Link>
        </section>
      )}
      {data && data.length > 0 && (
        <ul className="rejilla">
          {data.map((moto) => <MotorcycleCard key={moto.id} moto={moto} onDelete={() => { remove.reset(); setToDelete(moto); }} />)}
        </ul>
      )}

      <ConfirmDialog
        open={toDelete !== null}
        title="¿Eliminar esta moto?"
        confirmLabel="Eliminar"
        busy={remove.isPending}
        error={remove.error && !(remove.error instanceof ApiError && remove.error.status === 404) ? 'No se pudo eliminar. Inténtalo de nuevo.' : undefined}
        onConfirm={confirmDelete}
        onCancel={() => setToDelete(null)}
      >
        <p>Se eliminará <strong>{toDelete?.name}</strong>{toDelete && ` (${toDelete.brand} ${toDelete.model})`}.</p>
      </ConfirmDialog>
    </>
  );
}
