/** Rueda de moto estilizada, con el color de acento del tema. */
export function Rueda({ size = 28 }: { size?: number }) {
  const spokes = [0, 72, 144, 216, 288];
  return (
    <svg width={size} height={size} viewBox="0 0 32 32" aria-hidden="true" focusable="false">
      <circle cx="16" cy="16" r="13" fill="none" stroke="var(--acento)" strokeWidth="3" />
      {spokes.map((deg) => (
        <line key={deg} x1="16" y1="16" x2="16" y2="5.5" stroke="var(--acento)" strokeWidth="1.6"
          strokeLinecap="round" transform={`rotate(${deg} 16 16)`} />
      ))}
      <circle cx="16" cy="16" r="3" fill="var(--acento)" />
    </svg>
  );
}

export function Marca() {
  return (
    <span className="marca">
      <Rueda />
      <span>Moto<span className="acento">App</span></span>
    </span>
  );
}
