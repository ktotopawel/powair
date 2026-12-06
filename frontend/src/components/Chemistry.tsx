export function Formula({ code }: { code: string }) {
  const parts = code.split(/(\d+(?:\.\d+)?)/)
  return (
    <span>
      {parts.map((part, index) => (index % 2 === 1 ? <sub key={index}>{part}</sub> : part))}
    </span>
  )
}

export function Unit({ unit }: { unit: string }) {
  if (!unit.endsWith('m3')) return <span>{unit}</span>
  return (
    <span>
      {unit.slice(0, -1)}
      <sup>3</sup>
    </span>
  )
}
