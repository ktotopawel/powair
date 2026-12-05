import type { ReactNode } from 'react'

type StatePanelProps = {
  title: string
  children?: ReactNode
  tone?: 'neutral' | 'alert'
  action?: ReactNode
}

export function StatePanel({ title, children, tone = 'neutral', action }: StatePanelProps) {
  const toneClass =
    tone === 'alert' ? 'border-alert/30 bg-alert-soft text-alert' : 'border-rule bg-paper text-ink'
  return (
    <div role={tone === 'alert' ? 'alert' : 'status'} className={`rounded-lg border px-4 py-5 ${toneClass}`}>
      <p className="text-base font-semibold">{title}</p>
      {children && <div className="mt-1 text-sm text-pretty opacity-90">{children}</div>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  )
}

export function SecondaryButton({ onClick, children }: { onClick: () => void; children: ReactNode }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="inline-flex min-h-11 items-center rounded-md border border-current/30 bg-paper px-4 text-sm font-semibold text-ink hover:bg-haze"
    >
      {children}
    </button>
  )
}
