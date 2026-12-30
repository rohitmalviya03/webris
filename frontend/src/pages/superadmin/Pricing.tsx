import { useEffect, useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { IndianRupee, Save, Loader2 } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'
import type { PriceMap } from '../../types'

const rows: { code: string; label: string; hint: string }[] = [
  { code: 'TRIAL', label: 'Trial', hint: '30 days · 100 studies · 1 radiologist' },
  { code: 'STARTER', label: 'Starter', hint: '300 studies · 2 radiologists' },
  { code: 'PROFESSIONAL', label: 'Professional', hint: '1000 studies · 5 radiologists' },
  { code: 'ENTERPRISE', label: 'Enterprise', hint: '3000 studies · unlimited radiologists' },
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
    <div className="max-w-3xl space-y-6">
      <div className="flex items-center gap-3">
        <IndianRupee className="w-6 h-6 text-violet-600" />
        <div>
          <h1 className="text-xl font-bold text-gray-900">Pricing</h1>
          <p className="text-sm text-gray-500">Monthly price of each plan, its workstation add-on, and the charge per extra study</p>
        </div>
      </div>

      <div className="bg-white rounded-xl border border-gray-200 divide-y divide-gray-100">
        {isLoading ? (
          <div className="p-8 text-center text-gray-400">Loading…</div>
        ) : (
          <>
            <div className="grid grid-cols-[1fr_8rem_8rem_7rem_6rem] gap-3 px-5 py-2 text-xs font-medium text-gray-500 uppercase">
              <span>Plan</span><span>Plan (RIS)</span><span>Workstation add-on</span><span>Extra study</span><span className="text-right">Total / mo</span>
            </div>
            {rows.map(r => {
              const addon = `WORKSTATION_${r.code}`
              const total = Number(draft[r.code] || 0) + Number(draft[addon] || 0)
              return (
                <div key={r.code} className="grid grid-cols-[1fr_8rem_8rem_7rem_6rem] gap-3 items-center px-5 py-4">
                  <div>
                    <div className="text-sm font-medium text-gray-900">{r.label}</div>
                    <div className="text-xs text-gray-500">{r.hint}</div>
                  </div>
                  {[r.code, addon, `EXTRA_${r.code}`].map(code => (
                    <div key={code} className="flex items-center gap-1">
                      <span className="text-gray-500 text-sm">₹</span>
                      <input type="number" min="0" step="1" value={draft[code] ?? ''}
                        onChange={e => setDraft(d => ({ ...d, [code]: e.target.value }))}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm text-right" />
                    </div>
                  ))}
                  <div className="text-right text-sm font-semibold text-gray-900">₹{total.toLocaleString('en-IN')}</div>
                </div>
              )
            })}
          </>
        )}
      </div>

      <div className="bg-white rounded-xl border border-gray-200 divide-y divide-gray-100">
        <div className="px-5 py-2 text-xs font-medium text-gray-500 uppercase">Add-ons (per month, each)</div>
        {[
          { code: 'ADDON_EXTRA_CENTER', label: 'Extra center (branch)', hint: 'Every plan includes 1 center' },
          { code: 'ADDON_EXTRA_RADIOLOGIST', label: 'Extra radiologist', hint: 'Above the plan: Trial 1, Starter 2, Professional 5, Enterprise unlimited' },
        ].map(r => (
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
          A center pays its plan price each month, plus that plan's add-on when the workstation is on.
          Studies above the plan's monthly limit are charged at the extra-study price; with 0 (always on Trial) new studies stop at the limit.
          Approved plan requests record the amount for the approved months.
        </p>
      </div>
    </div>
  )
}
