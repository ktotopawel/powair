const FORMULA_PARTS = /(\d+(?:\.\d+)?)|(\D+)/g

export function Formula({ code }: { code: string }) {
  const parts = [...code.matchAll(FORMULA_PARTS)]
  return (
    <span>
      {parts.map(([part, digits], index) =>
        digits && index > 0 ? <sub key={index}>{part}</sub> : <span key={index}>{part}</span>,
      )}
    </span>
  )
}

export function Unit({ unit }: { unit: string }) {
  const match = /^(.*?m)([23])$/.exec(unit)
  if (!match) return <span>{unit}</span>
  return (
    <span>
      {match[1]}
      <sup>{match[2]}</sup>
    </span>
  )
}
