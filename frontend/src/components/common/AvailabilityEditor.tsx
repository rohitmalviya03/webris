import { useEffect, useState } from 'react'
import { Plus, X } from 'lucide-react'

/** A weekly reporting slot: day 1 (Mon) … 7 (Sun), times "HH:mm". End at or before start = runs past midnight. */
export interface AvailabilitySlot {
  dayOfWeek: number
  startTime: string
  endTime: string
}

type Range = { start: string; end: string }
type Mode = 'SAME' | 'BY_DAY'

export const DAYS = [
  { n: 1, short: 'Mon', long: 'Monday' }, { n: 2, short: 'Tue', long: 'Tuesday' },
  { n: 3, short: 'Wed', long: 'Wednesday' }, { n: 4, short: 'Thu', long: 'Thursday' },
  { n: 5, short: 'Fri', long: 'Friday' }, { n: 6, short: 'Sat', long: 'Saturday' },
  { n: 7, short: 'Sun', long: 'Sunday' },
]

const DEFAULT_RANGE: Range = { start: '09:00', end: '17:00' }

/** True when every chosen day has exactly the same time ranges. */
function sameEveryDay(byDay: Record<number, Range[]>) {
  const used = DAYS.filter(d => byDay[d.n]?.length)
  if (used.length === 0) return true
  const key = (rs: Range[]) => rs.map(r => `${r.start}-${r.end}`).join(',')
  return used.every(d => key(byDay[d.n]) === key(byDay[used[0].n]))
}

function toByDay(slots: AvailabilitySlot[]): Record<number, Range[]> {
  const out: Record<number, Range[]> = {}
  for (const s of slots) (out[s.dayOfWeek] ??= []).push({ start: s.startTime, end: s.endTime })
  return out
}

function toSlots(byDay: Record<number, Range[]>): AvailabilitySlot[] {
  return DAYS.flatMap(d => (byDay[d.n] ?? []).map(r => ({ dayOfWeek: d.n, startTime: r.start, endTime: r.end })))
}

export const overnight = (r: { start: string; end: string }) => r.end <= r.start

/** Human summary like "Mon–Sat 09:00–17:00" or "3 days a week". */
export function describeSlots(slots: AvailabilitySlot[]): string {
  if (!slots.length) return 'Hours not set'
  const byDay = toByDay(slots)
  const days = DAYS.filter(d => byDay[d.n]?.length)
  if (sameEveryDay(byDay)) {
    const ranges = byDay[days[0].n].map(r => `${r.start}–${r.end}`).join(', ')
    const dayText = days.length === 7 ? 'Every day'
      : days.map(d => d.n).join(',') === '1,2,3,4,5,6' ? 'Mon–Sat'
      : days.map(d => d.n).join(',') === '1,2,3,4,5' ? 'Mon–Fri'
      : days.map(d => d.short).join(', ')
    return `${dayText} ${ranges}`
  }
  return `${days.length} day${days.length === 1 ? '' : 's'} a week, different hours`
}

function RangeRow({ r, onChange, onRemove, canRemove }: {
  r: Range; onChange: (r: Range) => void; onRemove: () => void; canRemove: boolean
}) {
  return (
    <div className="flex items-center gap-2">
      <input type="time" value={r.start} onChange={e => onChange({ ...r, start: e.target.value })}
        className="input py-1.5 w-[120px]" aria-label="From" />
      <span className="text-gray-400 text-sm">to</span>
      <input type="time" value={r.end} onChange={e => onChange({ ...r, end: e.target.value })}
        className="input py-1.5 w-[120px]" aria-label="To" />
      {overnight(r) && r.start !== r.end && <span className="text-xs text-gray-500">next day</span>}
      {canRemove && (
        <button type="button" onClick={onRemove} aria-label="Remove time"
          className="p-1 text-gray-400 hover:text-red-600"><X className="w-4 h-4" /></button>
      )}
    </div>
  )
}

/**
 * Weekly reporting hours. "Same every day" picks days and one set of times;
 * "Different by day" gives each day its own times. Several time ranges per day are allowed.
 */
export default function AvailabilityEditor({ value, onChange }: {
  value: AvailabilitySlot[]
  onChange: (slots: AvailabilitySlot[]) => void
}) {
  const initial = toByDay(value)
  const [mode, setMode] = useState<Mode>(sameEveryDay(initial) ? 'SAME' : 'BY_DAY')
  const [byDay, setByDay] = useState<Record<number, Range[]>>(initial)

  // "Same every day" state, derived from what is saved
  const firstUsed = DAYS.find(d => initial[d.n]?.length)
  const [sameDays, setSameDays] = useState<number[]>(
    value.length ? DAYS.filter(d => initial[d.n]?.length).map(d => d.n) : [1, 2, 3, 4, 5, 6])
  const [sameRanges, setSameRanges] = useState<Range[]>(firstUsed ? initial[firstUsed.n] : [DEFAULT_RANGE])

  // Push changes up
  useEffect(() => {
    if (mode === 'SAME') {
      const next: Record<number, Range[]> = {}
      sameDays.forEach(d => { next[d] = sameRanges })
      onChange(toSlots(next))
    } else {
      onChange(toSlots(byDay))
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [mode, sameDays, sameRanges, byDay])

  const switchMode = (m: Mode) => {
    if (m === mode) return
    if (m === 'BY_DAY') {
      const next: Record<number, Range[]> = {}
      sameDays.forEach(d => { next[d] = sameRanges.map(r => ({ ...r })) })
      setByDay(next)
    }
    setMode(m)
  }

  const setDayRanges = (day: number, ranges: Range[]) => setByDay(b => ({ ...b, [day]: ranges }))

  return (
    <div className="space-y-4">
      <div className="inline-flex rounded-lg bg-gray-100 p-1 text-sm">
        {([['SAME', 'Same every day'], ['BY_DAY', 'Different by day']] as const).map(([m, label]) => (
          <button key={m} type="button" onClick={() => switchMode(m)}
            className={`px-3 py-1.5 rounded-md font-medium ${mode === m ? 'bg-white shadow-sm text-gray-900' : 'text-gray-500 hover:text-gray-800'}`}>
            {label}
          </button>
        ))}
      </div>

      {mode === 'SAME' ? (
        <div className="space-y-3">
          <div>
            <div className="text-xs font-medium text-gray-600 mb-1.5">Days</div>
            <div className="flex flex-wrap gap-1.5">
              {DAYS.map(d => {
                const on = sameDays.includes(d.n)
                return (
                  <button key={d.n} type="button" aria-pressed={on}
                    onClick={() => setSameDays(on ? sameDays.filter(x => x !== d.n) : [...sameDays, d.n].sort())}
                    className={`w-11 py-1.5 rounded-md text-xs font-medium border ${on ? 'bg-gray-900 border-gray-900 text-white' : 'bg-white border-gray-300 text-gray-700 hover:border-gray-900'}`}>
                    {d.short}
                  </button>
                )
              })}
            </div>
          </div>
          <div>
            <div className="text-xs font-medium text-gray-600 mb-1.5">Hours</div>
            <div className="space-y-2">
              {sameRanges.map((r, i) => (
                <RangeRow key={i} r={r} canRemove={sameRanges.length > 1}
                  onChange={nr => setSameRanges(sameRanges.map((x, j) => j === i ? nr : x))}
                  onRemove={() => setSameRanges(sameRanges.filter((_, j) => j !== i))} />
              ))}
              <button type="button" onClick={() => setSameRanges([...sameRanges, { start: '18:00', end: '21:00' }])}
                className="inline-flex items-center gap-1 text-xs font-medium text-primary-700 hover:text-primary-900">
                <Plus className="w-3.5 h-3.5" /> Add another time
              </button>
            </div>
          </div>
        </div>
      ) : (
        <div className="divide-y divide-gray-100 border border-gray-200 rounded-lg">
          {DAYS.map(d => {
            const ranges = byDay[d.n] ?? []
            const on = ranges.length > 0
            return (
              <div key={d.n} className="flex flex-wrap items-start gap-3 px-3 py-2.5">
                <label className="flex items-center gap-2 w-28 pt-1.5 text-sm">
                  <input type="checkbox" checked={on}
                    onChange={e => setDayRanges(d.n, e.target.checked ? [{ ...DEFAULT_RANGE }] : [])} />
                  {d.long}
                </label>
                {on ? (
                  <div className="space-y-2">
                    {ranges.map((r, i) => (
                      <RangeRow key={i} r={r} canRemove={ranges.length > 1}
                        onChange={nr => setDayRanges(d.n, ranges.map((x, j) => j === i ? nr : x))}
                        onRemove={() => setDayRanges(d.n, ranges.filter((_, j) => j !== i))} />
                    ))}
                    <button type="button" onClick={() => setDayRanges(d.n, [...ranges, { start: '18:00', end: '21:00' }])}
                      className="inline-flex items-center gap-1 text-xs font-medium text-primary-700 hover:text-primary-900">
                      <Plus className="w-3.5 h-3.5" /> Add time
                    </button>
                  </div>
                ) : <span className="pt-1.5 text-sm text-gray-400">Not available</span>}
              </div>
            )
          })}
        </div>
      )}
      <p className="text-xs text-gray-500">India time. A slot that ends before it starts, like 22:00 to 06:00, runs into the next morning.</p>
    </div>
  )
}

/** A slot whose start and end are the same cannot be saved. */
export const hasInvalidSlot = (slots: AvailabilitySlot[]) => slots.some(s => !s.startTime || !s.endTime || s.startTime === s.endTime)
