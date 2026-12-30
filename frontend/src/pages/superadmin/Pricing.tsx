import { useEffect, useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { IndianRupee, Save, Loader2 } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'
import type { PriceMap } from '../../types'
import PlanManager from './PlanManager'

/** Add-on and storage prices edited on this page; plan prices are edited on each plan. */
const ADDON_CODES = ['WORKSTATION_INSTALLATION', 'ADDON_EXTRA_CENTER', 'ADDON_EXTRA_RADIOLOGIST',
  'STORAGE_MONTH_1', 'STORAGE_MONTH_3', 'STORAGE_MONTH_6', 'STORAGE_YEAR_1', 'STORAGE_YEAR_3', 'STORAGE_YEAR_5']

export default function Pricing() {
  const qc = useQueryClient()
  const [draft, setDraft] = useState<Record<string, string>>({})
  const [loadingRec, setLoadingRec] = useState(false)

  const { data } = useQuery<PriceMap>({
    queryKey: ['admin-pricing'],
    queryFn: () => api.get('/admin/pricing').then(r => r.data),
  })

  useEffect(() => {
    if (data) setDraft(Object.fromEntries(Object.entries(data).map(([k, v]) => [k, String(v)])))
  }, [data])

  const saveMut = useMutation({
    mutationFn: () => api.put('/admin/pricing',
      Object.fromEntries(Object.entries(draft)
        .filter(([k]) => ADDON_CODES.includes(k))
        .map(([k, v]) => [k, Number(v || 0)]))),
    onSuccess: () => {
      toast.success('Prices saved')
      qc.invalidateQueries({ queryKey: ['admin-pricing'] })
    },
    onError: (e) => toast.error(
      (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Could not save prices'),
  })

  const invalid = Object.entries(draft).filter(([k]) => ADDON_CODES.includes(k)).some(([, v]) => v === '' || isNaN(Number(v)) || Number(v) < 0)

  return (
    <div className="max-w-3xl space-y-6">
      <div className="flex items-center gap-3">
        <IndianRupee className="w-6 h-6 text-primary-600" />
        <div>
          <h1 className="text-xl font-bold text-gray-900">Pricing</h1>
          <p className="text-sm text-gray-500">Plans, add-ons and image storage prices</p>
        </div>
      </div>

      <PlanManager />

      <div className="bg-white rounded-xl border border-gray-200 divide-y divide-gray-100">
        <div className="px-5 py-2 text-xs font-medium text-gray-500 uppercase">Add-ons</div>
        {[
          { code: 'WORKSTATION_INSTALLATION', label: 'Workstation installation (one-time)', hint: 'DICOM viewer + PACS setup, charged once. No monthly charge.' },
          { code: 'ADDON_EXTRA_CENTER', label: 'Extra center (branch), one-time', hint: "Above the centres included in the centre's plan" },
          { code: 'ADDON_EXTRA_RADIOLOGIST', label: 'Extra radiologist, per month', hint: "Above the radiologists included in the centre's plan (never charged on unlimited plans)" },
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

      <div className="bg-white rounded-xl border border-gray-200 divide-y divide-gray-100">
        <div className="px-5 py-2 text-xs font-medium text-gray-500 uppercase">Image storage (per study)</div>
        <div className="px-5 py-3 text-sm text-gray-600">10 days are free on every plan. A centre that keeps images longer pays this per study.</div>
        {[
          { code: 'STORAGE_MONTH_1', label: 'Keep images 1 month' },
          { code: 'STORAGE_MONTH_3', label: 'Keep images 3 months' },
          { code: 'STORAGE_MONTH_6', label: 'Keep images 6 months' },
          { code: 'STORAGE_YEAR_1', label: 'Keep images 1 year' },
          { code: 'STORAGE_YEAR_3', label: 'Keep images 3 years' },
          { code: 'STORAGE_YEAR_5', label: 'Keep images 5 years' },
        ].map(r => (
          <div key={r.code} className="flex items-center gap-4 px-5 py-3">
            <div className="flex-1 text-sm font-medium text-gray-900">{r.label}</div>
            <div className="flex items-center gap-1">
              <span className="text-gray-500 text-sm">₹</span>
              <input type="number" min="0" step="0.01" value={draft[r.code] ?? ''}
                onChange={e => setDraft(d => ({ ...d, [r.code]: e.target.value }))}
                className="w-32 border border-gray-300 rounded-lg px-3 py-2 text-sm text-right" />
              <span className="text-gray-400 text-xs w-12">/ study</span>
            </div>
          </div>
        ))}
      </div>

      <div className="flex items-center gap-3">
        <button onClick={() => saveMut.mutate()} disabled={saveMut.isPending || invalid}
          className="inline-flex items-center gap-2 bg-primary-600 hover:bg-primary-700 text-white text-sm font-medium px-4 py-2 rounded-lg disabled:opacity-60">
          {saveMut.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <Save className="w-4 h-4" />}
          Save add-on prices
        </button>
        <button type="button" disabled={loadingRec}
          onClick={async () => {
            setLoadingRec(true)
            try {
              const { data: rec } = await api.get<PriceMap>('/admin/pricing/recommended')
              setDraft(d => ({ ...d, ...Object.fromEntries(Object.entries(rec).filter(([k]) => ADDON_CODES.includes(k)).map(([k, v]) => [k, String(v)])) }))
              toast.success('Recommended prices filled in. Review and save.')
            } catch {
              toast.error('Could not load recommended prices')
            } finally {
              setLoadingRec(false)
            }
          }}
          className="text-sm text-primary-700 border border-primary-300 hover:bg-primary-50 px-3 py-2 rounded-lg whitespace-nowrap">
          Use recommended add-on prices
        </button>
        <p className="text-xs text-gray-500">
          The workstation and extra centres are charged once; extra radiologists and storage are charged monthly.
        </p>
      </div>
    </div>
  )
}
