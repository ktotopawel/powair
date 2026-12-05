import { useEffect, useEffectEvent, useState } from 'react'

export function useDebouncedField(committed: string, onCommit: (value: string) => void, delay = 350) {
  const [draft, setDraft] = useState(committed)
  const [lastCommitted, setLastCommitted] = useState(committed)

  if (committed !== lastCommitted) {
    setLastCommitted(committed)
    if (committed !== draft.trim()) setDraft(committed)
  }

  const commit = useEffectEvent((value: string) => onCommit(value))

  useEffect(() => {
    const value = draft.trim()
    if (value === committed) return
    const timer = setTimeout(() => commit(value), delay)
    return () => clearTimeout(timer)
  }, [draft, committed, delay])

  return {
    draft,
    setDraft,
    flush: () => {
      if (draft.trim() !== committed) onCommit(draft.trim())
    },
  }
}
