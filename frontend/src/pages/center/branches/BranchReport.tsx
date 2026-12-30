import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { BarChart3, Printer } from 'lucide-react'
import api from '../../../services/api'
import type { BranchReportRow } from '../../../types'

const iso = (d: Date) =>
  `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
const inr = (v: number) => `₹${Number(v || 0).toLocaleString('en-IN', { maximumFractionDigits: 2 })}`

type Preset = 'today' | 'yesterday' | 'month' | 'lastMonth' | 'custom'

function range(p: Preset): [string, string] {
  const now = new Date()
  if (p === 'yesterday') {
    const y = new Date(now); y.setDate(now.getDate() - 1); return [iso(y), iso(y)]
  }
  if (p === 'month') return [iso(new Date(now.getFullYear(), now.getMonth(), 1)), iso(now)]
  if (p === 'lastMonth') {
    return [iso(new Date(now.getFullYear(), now.getMonth() - 1, 1)), iso(new Date(now.getFullYear(), now.getMonth(), 0))]
  }
  return [iso(now), iso(now)]
}

export default function BranchReport() {
  const [preset, setPreset] = useState<Preset>('today')
  const [[from, to], setRange] = useState<[string, string]>(range('today'))

  const choose = (p: Preset) => { setPreset(p); if (p !== 'custom') setRange(range(p)) }

  const { data = [], isLoading } = useQuery<BranchReportRow[]>({
    queryKey: ['branch-report', from, to],
    queryFn: () => api.get('/branches/report', { params: { from, to } }).then(r => r.data),
  })

  const modes = useMemo(() => {
    const set = new Set<string>()
    data.forEach(r => Object.keys(r.byPaymentMode ?? {}).forEach(m => set.add(m)))
    return Array.from(set).sort()
  }, [data])

  const total = data.reduce((a, r) => ({
    studies: a.studies + r.studies, bills: a.bills + r.bills,
    discount: a.discount + Number(r.discount), collection: a.collection + Number(r.collection),
  }), { studies: 0, bills: 0, discount: 0, collection: 0 })

  return (
    <div>
      <div className="page-header print:hidden">
        <div className="flex items-center gap-3">
          <BarChart3 className="w-6 h-6 text-primary-600" />
          <div>
            <h1 className="page-title">Branch Report</h1>
            <p className="text-sm text-gray-500">Studies and collection by branch</p>
          </div>
        </div>
        <button onClick={() => window.print()} className="btn-secondary"><Printer className="w-4 h-4" /> Print</button>
      </div>

      <div className="card p-4 mb-4 flex flex-wrap items-end gap-3 print:hidden">
        {([
          ['today', 'Today'], ['yesterday', 'Yesterday'], ['month', 'This month'], ['lastMonth', 'Last month'], ['custom', 'Custom'],
        ] as [Preset, string][]).map(([p, label]) => (
          <button key={p} onClick={() => choose(p)}
            className={`px-3 py-1.5 rounded-lg text-sm border ${preset === p ? 'bg-primary-600 text-white border-primary-600' : 'bg-white text-gray-600 border-gray-300'}`}>
            {label}
          </button>
        ))}
        {preset === 'custom' && (
          <div className="flex items-end gap-2">
            <div>
              <label className="label">From</label>
              <input type="date" value={from} onChange={e => setRange([e.target.value, to])} className="input" />
            </div>
            <div>
              <label className="label">To</label>
              <input type="date" value={to} min={from} onChange={e => setRange([from, e.target.value])} className="input" />
            </div>
          </div>
        )}
      </div>

      <p className="text-sm text-gray-600 mb-2">{from === to ? from : `${from} to ${to}`}</p>

      <div className="card">
        <div className="table-container">
          <table className="table">
            <thead>
              <tr>
                {['Branch', 'Studies', 'Bills', 'Discount', ...modes, 'Collection'].map(h => <th key={h} className="th">{h}</th>)}
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-50">
              {isLoading ? (
                <tr><td colSpan={5 + modes.length} className="td text-center py-10 text-gray-400">Loading…</td></tr>
              ) : data.map(r => (
                <tr key={r.branchId}>
                  <td className="td font-medium">
                    {r.branchName}
                    {r.main && <span className="ml-2 text-xs bg-primary-50 text-primary-700 px-2 py-0.5 rounded-full">Main</span>}
                  </td>
                  <td className="td">{r.studies}</td>
                  <td className="td">{r.bills}</td>
                  <td className="td text-gray-500">{inr(Number(r.discount))}</td>
                  {modes.map(m => <td key={m} className="td">{inr(Number(r.byPaymentMode?.[m] ?? 0))}</td>)}
                  <td className="td font-semibold">{inr(Number(r.collection))}</td>
                </tr>
              ))}
            </tbody>
            {data.length > 1 && (
              <tfoot>
                <tr className="bg-gray-50 font-semibold">
                  <td className="td">Total</td>
                  <td className="td">{total.studies}</td>
                  <td className="td">{total.bills}</td>
                  <td className="td">{inr(total.discount)}</td>
                  {modes.map(m => (
                    <td key={m} className="td">{inr(data.reduce((a, r) => a + Number(r.byPaymentMode?.[m] ?? 0), 0))}</td>
                  ))}
                  <td className="td">{inr(total.collection)}</td>
                </tr>
              </tfoot>
            )}
          </table>
        </div>
      </div>
    </div>
  )
}
