import { useEffect, useRef, type ReactNode } from 'react';

interface Props {
  open: boolean;
  title: string;
  confirmLabel: string;
  busy?: boolean;
  error?: string;
  onConfirm(): void;
  onCancel(): void;
  children: ReactNode;
}

/** Diálogo modal nativo: el navegador se encarga del foco, de Esc y de bloquear lo de atrás. */
export function ConfirmDialog({ open, title, confirmLabel, busy, error, onConfirm, onCancel, children }: Props) {
  const ref = useRef<HTMLDialogElement>(null);

  useEffect(() => {
    const dialog = ref.current;
    if (!dialog) return;
    if (open && !dialog.open) dialog.showModal();
    if (!open && dialog.open) dialog.close();
  }, [open]);

  return (
    <dialog ref={ref} className="dialogo" onCancel={(e) => { e.preventDefault(); if (!busy) onCancel(); }}>
      <h2>{title}</h2>
      <div>{children}</div>
      {error && <p className="campo-error" role="alert">{error}</p>}
      <div className="acciones">
        <button type="button" className="btn btn-secundario" onClick={onCancel} disabled={busy}>Cancelar</button>
        <button type="button" className="btn btn-peligro" onClick={onConfirm} disabled={busy}>
          {busy ? 'Eliminando…' : confirmLabel}
        </button>
      </div>
    </dialog>
  );
}
