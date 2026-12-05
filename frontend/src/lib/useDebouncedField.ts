import { useEffect, useEffectEvent, useState } from 'react'

export function useDebouncedField(committed: string, onCommit: (value: string) => void, delay = 350) {
  const [draft, setDraft] = useState(committed)
  const [lastCommitted, setLastCommitted] = useState(committed)
  const [pending, setPending] = useState<string | null>(null)

  if (committed !== lastCommitted) {
    setLastCommitted(committed)
    if (committed === pending) {
      setPending(null)
    } else {
      setPending(null)
      setDraft(committed)
    }
  }

  const send = (value: string) => {
    setPending(value)
    onCommit(value)
  }

  const commit = useEffectEvent(send)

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
      const value = draft.trim()
      if (value !== committed) send(value)
    },
  }
}
