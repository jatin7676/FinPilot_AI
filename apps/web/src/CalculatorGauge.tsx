import { useState } from 'react'
import type { ReactNode } from 'react'

export type GaugeSegment = {
  id: string
  label: string
  amount: number
  formatted: string
  color: string
  hint?: string
}

/**
 * Interactive SVG open-ring arc gauge styled for FinPilot AI.
 * Displays strictly API-calculated numbers (no client-side financial formulas).
 */
export function CalculatorGauge({
  eyebrow,
  primaryLabel,
  primaryValue,
  statusText,
  statusTone = 'neutral',
  segments,
  totalForArc,
  centerIcon,
  loading = false,
  footer,
}: {
  eyebrow: string
  primaryLabel: string
  primaryValue: string
  statusText?: string
  statusTone?: 'good' | 'warn' | 'neutral'
  segments: GaugeSegment[]
  totalForArc: number
  centerIcon: string
  loading?: boolean
  footer?: ReactNode
}) {
  const [activeId, setActiveId] = useState<string | null>(null)
  const safeTotal = totalForArc > 0 ? totalForArc : 1

  // 240° open ring centered at the top (starts at 150°, sweeps clockwise to 390°).
  const size = 260
  const cx = size / 2
  const cy = 136
  const radius = 98
  const strokeWidth = 18
  const arcAngle = 240
  const circumference = 2 * Math.PI * radius
  const arcLength = (arcAngle / 360) * circumference

  // Build consecutive arc offsets from the API-provided amounts.
  let consumed = 0
  const plotted = segments.map(segment => {
    const rawValue = Math.max(0, segment.amount)
    const share = Math.min(1, rawValue / safeTotal)
    const length = Math.max(0, Math.min(arcLength - consumed, share * arcLength))
    const offset = consumed
    consumed += length
    return {
      ...segment,
      sharePercent: totalForArc > 0 ? (rawValue / totalForArc) * 100 : 0,
      length,
      offset,
    }
  })

  const activeSegment = plotted.find(seg => seg.id === activeId) ?? null
  const displayLabel = activeSegment ? `${activeSegment.label} (${activeSegment.sharePercent.toFixed(1)}%)` : primaryLabel
  const displayValue = activeSegment ? activeSegment.formatted : primaryValue
  const summaryLabel = `${eyebrow}: ${primaryLabel} ${primaryValue}. ${plotted
    .map(seg => `${seg.label} ${seg.formatted} (${seg.sharePercent.toFixed(1)}%)`)
    .join(', ')}`

  return (
    <div className={`calc-gauge-card ${loading ? 'is-updating' : ''}`} aria-live="polite">
      <div className="calc-gauge-header">
        <p className="eyebrow">{eyebrow}</p>
        {statusText && (
          <span className={`calc-status-pill tone-${statusTone}`}>
            {loading ? 'Updating…' : statusText}
          </span>
        )}
        {!statusText && loading && <span className="calc-status-pill tone-neutral">Updating…</span>}
      </div>

      <div className="calc-gauge-visual">
        <svg
          className="calc-gauge-svg"
          viewBox={`0 0 ${size} 198`}
          role="img"
          aria-label={summaryLabel}
        >
          {/* Base background track rotated so the 240° arc opens cleanly at the bottom */}
          <g transform={`rotate(150 ${cx} ${cy})`}>
            <circle
              cx={cx}
              cy={cy}
              r={radius}
              fill="none"
              stroke="#ebf1ed"
              strokeWidth={strokeWidth}
              strokeLinecap="round"
              strokeDasharray={`${arcLength} ${circumference}`}
            />
            {plotted.map(segment => {
              if (segment.length <= 0.4) return null
              const isHighlighted = activeId === segment.id
              const isDimmed = activeId !== null && !isHighlighted
              return (
                <circle
                  key={segment.id}
                  cx={cx}
                  cy={cy}
                  r={radius}
                  fill="none"
                  stroke={segment.color}
                  strokeWidth={isHighlighted ? strokeWidth + 5 : strokeWidth}
                  strokeLinecap={plotted.length === 1 || segment.offset === 0 ? 'round' : 'butt'}
                  strokeDasharray={`${segment.length} ${circumference}`}
                  strokeDashoffset={-segment.offset}
                  className={`calc-gauge-segment ${isDimmed ? 'dimmed' : ''}`}
                  tabIndex={0}
                  role="button"
                  aria-label={`${segment.label}: ${segment.formatted}, ${segment.sharePercent.toFixed(1)} percent`}
                  onPointerEnter={() => setActiveId(segment.id)}
                  onPointerLeave={() => setActiveId(null)}
                  onFocus={() => setActiveId(segment.id)}
                  onBlur={() => setActiveId(null)}
                >
                  <title>{`${segment.label}: ${segment.formatted} (${segment.sharePercent.toFixed(1)}%)`}</title>
                </circle>
              )
            })}
          </g>
        </svg>

        <div className="calc-gauge-center">
          <span className="calc-gauge-icon" aria-hidden="true">{centerIcon}</span>
          <strong className={activeSegment ? 'is-segment' : ''}>{displayValue}</strong>
          <small>{displayLabel}</small>
        </div>
      </div>

      <div className="calc-gauge-breakdown" role="list">
        {plotted.map(segment => {
          const isHighlighted = activeId === segment.id
          return (
            <button
              type="button"
              key={segment.id}
              className={`calc-breakdown-item ${isHighlighted ? 'active' : ''}`}
              onPointerEnter={() => setActiveId(segment.id)}
              onPointerLeave={() => setActiveId(null)}
              onFocus={() => setActiveId(segment.id)}
              onBlur={() => setActiveId(null)}
            >
              <span className="calc-breakdown-dot" style={{ backgroundColor: segment.color }} aria-hidden="true" />
              <span className="calc-breakdown-copy">
                <span className="calc-breakdown-label">
                  {segment.label}
                  <em>{segment.sharePercent.toFixed(1)}%</em>
                </span>
                <strong>{segment.formatted}</strong>
                {segment.hint && <small>{segment.hint}</small>}
              </span>
            </button>
          )
        })}
      </div>

      {footer && <div className="calc-gauge-footer">{footer}</div>}
    </div>
  )
}

/**
 * Paired numeric input + sleek FinPilot-styled progress slider bar with min/max tick labels.
 */
export function SliderMoneyField({
  label,
  value,
  onChange,
  min,
  max,
  step,
  minLabel,
  maxLabel,
}: {
  label: string
  value: string
  onChange: (value: string) => void
  min: number
  max: number
  step: number
  minLabel: string
  maxLabel: string
}) {
  const numeric = Number(value)
  const clamped = Number.isFinite(numeric) ? Math.min(max, Math.max(min, numeric)) : min
  const percent = max > min ? ((clamped - min) / (max - min)) * 100 : 0

  return (
    <div className="slider-field">
      <label>
        {label} (₹)
        <input
          type="number"
          min={0}
          step="0.01"
          inputMode="decimal"
          required
          value={value}
          onChange={event => onChange(event.target.value)}
        />
      </label>
      <input
        type="range"
        className="fp-slider"
        aria-label={`${label} slider`}
        min={min}
        max={max}
        step={step}
        value={clamped}
        style={{ background: `linear-gradient(to right, var(--green) ${percent}%, #e3ebe5 ${percent}%)` }}
        onChange={event => onChange(event.target.value)}
      />
      <div className="slider-ticks" aria-hidden="true">
        <span>{minLabel}</span>
        <span>{maxLabel}</span>
      </div>
    </div>
  )
}

export function SliderNumberField({
  label,
  value,
  onChange,
  min,
  max,
  step,
  sliderMax,
  minLabel,
  maxLabel,
  inputStep,
  unit = '',
}: {
  label: string
  value: string
  onChange: (value: string) => void
  min: number
  max: number
  step: number
  sliderMax?: number
  minLabel: string
  maxLabel: string
  inputStep?: string | number
  unit?: string
}) {
  const effectiveSliderMax = sliderMax ?? max
  const numeric = Number(value)
  const clamped = Number.isFinite(numeric) ? Math.min(effectiveSliderMax, Math.max(min, numeric)) : min
  const percent = effectiveSliderMax > min ? ((clamped - min) / (effectiveSliderMax - min)) * 100 : 0

  return (
    <div className="slider-field">
      <label>
        {label}
        <input
          type="number"
          min={min}
          max={max}
          step={inputStep ?? step}
          required
          value={value}
          onChange={event => onChange(event.target.value)}
        />
      </label>
      <input
        type="range"
        className="fp-slider"
        aria-label={`${label} slider`}
        min={min}
        max={effectiveSliderMax}
        step={step}
        value={clamped}
        style={{ background: `linear-gradient(to right, var(--green) ${percent}%, #e3ebe5 ${percent}%)` }}
        onChange={event => onChange(event.target.value)}
      />
      <div className="slider-ticks" aria-hidden="true">
        <span>{minLabel}{unit}</span>
        <span>{maxLabel}{unit}</span>
      </div>
    </div>
  )
}
