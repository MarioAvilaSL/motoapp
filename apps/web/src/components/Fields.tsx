import { useId, type InputHTMLAttributes, type TextareaHTMLAttributes } from 'react';

interface Common {
  label: string;
  error?: string;
  hint?: string;
}

export function TextField({ label, error, hint, ...input }: Common & InputHTMLAttributes<HTMLInputElement>) {
  const id = useId();
  const note = error ?? hint;
  return (
    <div className="campo">
      <label htmlFor={id}>{label}</label>
      <input id={id} aria-invalid={error ? true : undefined} aria-describedby={note ? `${id}-nota` : undefined} {...input} />
      {note && <p id={`${id}-nota`} className={error ? 'campo-error' : 'campo-ayuda'}>{note}</p>}
    </div>
  );
}

export function TextArea({ label, error, hint, ...input }: Common & TextareaHTMLAttributes<HTMLTextAreaElement>) {
  const id = useId();
  const note = error ?? hint;
  return (
    <div className="campo">
      <label htmlFor={id}>{label}</label>
      <textarea id={id} rows={4} aria-invalid={error ? true : undefined} aria-describedby={note ? `${id}-nota` : undefined} {...input} />
      {note && <p id={`${id}-nota`} className={error ? 'campo-error' : 'campo-ayuda'}>{note}</p>}
    </div>
  );
}
