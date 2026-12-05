import { useEffect, useState } from 'react'

const DELAY_MS = 350

export function useDebouncedField(committed: string, onCommit: (value: string) => void) {
  const [draft, setDraft] = useState(committed)
  const [previousCommitted, setPreviousCommitted] = useState(committed)

  if (committed !== previousCommitted) {
    setPreviousCommitted(committed)
    setDraft(committed)
  }

  useEffect(() => {
    if (draft === committed) return
    const timer = setTimeout(() => onCommit(draft), DELAY_MS)
    return () => clearTimeout(timer)
  }, [draft, committed, onCommit])

  return [draft, setDraft] as const
}
