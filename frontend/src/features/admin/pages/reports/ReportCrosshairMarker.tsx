export interface CrosshairMarkerProps {
  cx?: number
  cy?: number
  color?: string
}

/** Dấu thập (+) kèm tâm tròn nổi bật tại đúng điểm dữ liệu đang rê chuột. */
export function CrosshairMarker({ cx, cy, color = 'var(--primary)' }: CrosshairMarkerProps) {
  if (typeof cx !== 'number' || typeof cy !== 'number' || !Number.isFinite(cx) || !Number.isFinite(cy)) {
    return <g />
  }
  const arm = 9
  return (
    <g pointerEvents="none">
      <line
        x1={cx - arm}
        y1={cy}
        x2={cx + arm}
        y2={cy}
        stroke={color}
        strokeWidth={1.5}
        strokeLinecap="round"
      />
      <line
        x1={cx}
        y1={cy - arm}
        x2={cx}
        y2={cy + arm}
        stroke={color}
        strokeWidth={1.5}
        strokeLinecap="round"
      />
      <circle cx={cx} cy={cy} r={4.5} fill="var(--card)" stroke={color} strokeWidth={2} />
      <circle cx={cx} cy={cy} r={2} fill={color} />
    </g>
  )
}
