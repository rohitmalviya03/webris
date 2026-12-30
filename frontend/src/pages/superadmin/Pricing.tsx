import { useEffect, useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { IndianRupee, Save, Loader2 } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'
import type { PriceMap } from '../../types'

const rows: { code: string; label: string; hint: string }[] = [
  { code: 'TRIAL', label: 'Trial plan', hint: 'Usually 0' },
  { code: 'STARTER', label: 'Starter plan', hint: '300 studies / month' },
  { code: 'PROFESSIONAL', label: 'Professional plan', hint: '1000 studies / month' },
  { code: 'ENTERPRISE', label: 'Enterprise plan', hint: 'Unlimited studies' },
  { code: 'WORKSTATION_ADDON', label: 'Workstation add-on', hint: 'DICOM viewer + PACS, added to any plan' },
]

export default function Pricing() {
  const qc = useQueryClient()
  const [draft, setDraft] = useState<Record<string, string>>({})

  const { data, isLoading } = useQuery<PriceMap>({
    queryKey: ['admin-pricing'],
    queryFn: () => api.get('/admin/pricing').then(r => r.data),
  })

  useEffect(() => {
    if (data) setDraft(Object.fromEntries(Object.entries(data).map(([k, v]) => [k, String(v)])))
  }, [data])

  const saveMut = useMutation({
    mutationFn: () => api.put('/admin/pricing',
      Object.fromEntries(Object.entries(draft).map(([k, v]) => [k, Number(v || 0)]))),
    onSuccess: () => {
      toast.success('Prices saved')
      qc.invalidateQueries({ queryKey: ['admin-pricing'] })
    },
    onError: (e) => toast.error(
      (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Could not save prices'),
  })

  const invalid = Object.values(draft).some(v => v === '' || isNaN(Number(v)) || Number(v) < 0)

  return (
    <div className="max-w-2xl space-y-6">
      <div className="flex items-center gap-3">
        <IndianRupee className="w-6 h-6 text-violet-600" />
        <div>
          <h1 className="text-xl font-bold text-gray-900">Pricing</h1>
          <p className="text-sm text-gray-500">Monthly prices of plans and the workstation add-on</p>
        </div>
      </div>

      <div className="bg-white rounded-xl border border-gray-200 divide-y divide-gray-100">
        {isLoading ? (
          <div className="p-8 text-center text-gray-400">Loading…</div>
        ) : rows.map(r => (
          <div key={r.code} className="flex items-center gap-4 px-5 py-4">
            <div className="flex-1">
              <div className="text-sm font-medium text-gray-900">{r.label}</div>
              <div className="text-xs text-gray-500">{r.hint}</div>
            </div>
            <div className="flex items-center gap-1">
              <span className="text-gray-500 text-sm">₹</span>
              <input type="number" min="0" step="1" value={draft[r.code] ?? ''}
                onChange={e => setDraft(d => ({ ...d, [r.code]: e.target.value }))}
                className="w-32 border border-gray-300 rounded-lg px-3 py-2 text-sm text-right" />
              <span className="text-gray-400 text-xs w-10">/ mo</span>
            </div>
          </div>
        ))}
      </div>

      <div className="flex items-center gap-3">
        <button onClick={() => saveMut.mutate()} disabled={saveMut.isPending || invalid}
          className="inline-flex items-center gap-2 bg-violet-600 hover:bg-violet-700 text-white text-sm font-medium px-4 py-2 rounded-lg disabled:opacity-60">
          {saveMut.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <Save className="w-4 h-4" />}
          Save prices
        </button>
        <p className="text-xs text-gray-500">
          A center pays its plan price, plus the add-on price when the workstation is on.
          Approved plan requests record the amount for the approved months.
        </p>
      </div>
    </div>
  )
}
