/** LabNexa RIS mark: a scan ring on reading-room navy. */
export function LogoMark({ size = 28, onDark = false }: { size?: number; onDark?: boolean }) {
  return (
    <svg width={size} height={size} viewBox="0 0 26 26" aria-hidden="true" className="flex-shrink-0">
      <rect width="26" height="26" rx="7" fill={onDark ? '#245C77' : '#13293A'} />
      <circle cx="13" cy="13" r="6.5" fill="none" stroke="#7FC4E0" strokeWidth="2" />
      <circle cx="13" cy="13" r="2" fill="#FAFBFB" />
    </svg>
  )
}

/** Sidebar brand block: mark, product name and a short portal line. */
export function SidebarBrand({ subtitle }: { subtitle: string }) {
  return (
    <div className="flex items-center gap-3 px-5 py-5 border-b border-white/10">
      <LogoMark size={34} onDark />
      <div className="min-w-0">
        <div className="font-display font-semibold text-[17px] leading-tight text-white">LabNexa RIS</div>
        <div className="text-primary-300 text-xs truncate max-w-[150px]">{subtitle}</div>
      </div>
    </div>
  )
}
