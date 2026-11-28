/** Mark: a shield (integrity) holding a page, sealed with a gold check. */
export function LogoMark({ className = "size-8", inverse = false }: { className?: string; inverse?: boolean }) {
  const shield = inverse ? "#FFFFFF" : "#2563EB";
  const page = inverse ? "#0B1220" : "#FFFFFF";
  return (
    <svg viewBox="0 0 32 32" className={className} aria-hidden>
      <path d="M16 2.5 27 6.6v8.2c0 7-4.6 12.2-11 14.7C9.6 27 5 21.8 5 14.8V6.6z" fill={shield} />
      <path d="M11 9.5h7.2l3.3 3.3V21H11z" fill={page} />
      <path d="M18.2 9.5v3.3h3.3" fill="none" stroke={shield} strokeWidth="1.2" />
      <circle cx="21.5" cy="21.5" r="5" fill="#22C55E" stroke={inverse ? "#0B1220" : "#FFFFFF"} strokeWidth="1.6" />
      <path d="m19.3 21.6 1.5 1.5 2.9-3.1" fill="none" stroke="#FFFFFF" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

export function Logo({ inverse = false }: { inverse?: boolean }) {
  return (
    <span className="inline-flex items-center gap-2.5">
      <LogoMark inverse={inverse} />
      <span className={`font-display text-[1.1875rem] font-bold tracking-[-0.03em] ${inverse ? "text-paper" : "text-ink"}`}>Integrity Desk</span>
    </span>
  );
}
