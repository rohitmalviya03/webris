import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { Building2, Plus, Pencil, Power, Loader2, IndianRupee } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../../services/api'
import Modal from '../../../components/common/Modal'
import type { Branch, PlanInfo, BranchTestPriceItem } from '../../../types'

function errMsg(e: unknown, fallback: string) {
  return (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? fallback
}

export default function Branches() {
  const qc = useQueryClient()
  const [editing, setEditing] = useState<Branch | 'new' | null>(null)
  const [form, setForm] = useState({ name: '', address: '', phone: '' })
  const [pricing, setPricing] = useState<Branch | null>(null)
  const [priceDraft, setPriceDraft] = useState<Record<number, string>>({})

  const { data: testPrices = [], isFetching: loadingPrices } = useQuery<BranchTestPriceItem[]>({
    queryKey: ['branch-test-prices', pricing?.id],
    queryFn: () => api.get(`/branches/${pricing!.id}/test-prices`).then(r => r.data),
    enabled: !!pricing,
  })
  const openPrices = (b: Branch) => { setPriceDraft({}); setPricing(b) }
  const savePricesMut = useMutation({
    mutationFn: () => api.put(`/branches/${pricing!.id}/test-prices`,
      testPrices.map(t => {
        const v = priceDraft[t.testId] ?? (t.branchPrice != null ? String(t.branchPrice) : '')
        return { testId: t.testId, branchPrice: v === '' ? null : Number(v) }
      })),
    onSuccess: () => {
      toast.success('Branch prices saved')
      qc.invalidateQueries({ queryKey: ['branch-test-prices'] })
      setPricing(null)
    },
    onError: (e) => toast.error(errMsg(e, 'Could not save prices')),
  })

  const { data: branches = [], isLoading } = useQuery<Branch[]>({
    queryKey: ['branches'],
    queryFn: () => api.get('/branches').then(r => r.data),
  })
  const { data: plan } = useQuery<PlanInfo>({
    queryKey: ['my-plan'],
    queryFn: () => api.get('/centers/my/plan').then(r => r.data),
  })

  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['branches'] })
    qc.invalidateQueries({ queryKey: ['my-plan'] })
  }

  const saveMut = useMutation({
    mutationFn: () => editing === 'new'
      ? api.post('/branches', form)
      : api.put(`/branches/${(editing as Branch).id}`, form),
    onSuccess: () => { toast.success('Branch saved'); setEditing(null); refresh() },
    onError: (e) => toast.error(errMsg(e, 'Could not save the branch')),
  })

  const toggleMut = useMutation({
    mutationFn: (id: number) => api.post(`/branches/${id}/toggle`),
    onSuccess: () => { toast.success('Branch updated'); refresh() },
    onError: (e) => toast.error(errMsg(e, 'Could not update the branch')),
  })

  const active = branches.filter(b => b.active).length
  const allowed = plan?.branchesAllowed ?? 1
  const full = active >= allowed

  const open = (b: Branch | 'new') => {
    setForm(b === 'new' ? { name: '', address: '', phone: '' }
      : { name: b.name, address: b.address ?? '', phone: b.phone ?? '' })
    setEditing(b)
  }

  return (
    <div>
      <div className="page-header">
        <div className="flex items-center gap-3">
          <Building2 className="w-6 h-6 text-primary-600" />
          <div>
            <h1 className="page-title">Branches</h1>
            <p className="text-sm text-gray-500">{active} of {allowed} centers in use</p>
          </div>
        </div>
        <button onClick={() => open('new')} disabled={full} className="btn-primary disabled:opacity-50"
          title={full ? 'Add an extra center from My Plan first' : undefined}>
          <Plus className="w-4 h-4" /> Add branch
        </button>
      </div>

      {full && (
        <div className="mb-4 bg-amber-50 border border-amber-200 text-amber-800 text-sm rounded-lg px-4 py-3">
          Your plan includes {allowed} center{allowed === 1 ? '' : 's'}. To open another branch, add an extra center
          {plan ? ` (₹${Number(plan.extraCenterPrice).toLocaleString('en-IN')} one-time each)` : ''} from{' '}
          <Link to="/center/plan" className="font-semibold underline">My Plan</Link>.
        </div>
      )}

      <div className="card">
        <div className="table-container">
          <table className="table">
            <thead>
              <tr>{['Branch', 'Address', 'Phone', 'Studies', 'Status', 'Actions'].map(h => <th key={h} className="th">{h}</th>)}</tr>
            </thead>
            <tbody className="divide-y divide-gray-50">
              {isLoading ? (
                <tr><td colSpan={6} className="td text-center py-10 text-gray-400">Loading…</td></tr>
              ) : branches.map(b => (
                <tr key={b.id} className="hover:bg-gray-50">
                  <td className="td font-medium">
                    {b.name}
                    {b.main && <span className="ml-2 text-xs bg-primary-50 text-primary-700 px-2 py-0.5 rounded-full">Main</span>}
                  </td>
                  <td className="td text-gray-600">{b.address ?? '—'}</td>
                  <td className="td text-gray-600">{b.phone ?? '—'}</td>
                  <td className="td">{b.studies}</td>
                  <td className="td">
                    <span className={`text-xs font-semibold px-2 py-0.5 rounded-full ${b.active ? 'bg-green-100 text-green-700' : 'bg-gray-100 text-gray-600'}`}>
                      {b.active ? 'Active' : 'Off'}
                    </span>
                  </td>
                  <td className="td">
                    <div className="flex items-center gap-3">
                      <button onClick={() => open(b)} className="inline-flex items-center gap-1 text-primary-600 hover:text-primary-800 text-xs font-medium">
                        <Pencil className="w-3 h-3" /> Edit
                      </button>
                      <button onClick={() => openPrices(b)} className="inline-flex items-center gap-1 text-gray-600 hover:text-gray-900 text-xs font-medium">
                        <IndianRupee className="w-3 h-3" /> Test prices
                      </button>
                      {!b.main && (
                        <button onClick={() => toggleMut.mutate(b.id)} disabled={toggleMut.isPending}
                          className="inline-flex items-center gap-1 text-gray-600 hover:text-gray-900 text-xs font-medium">
                          <Power className="w-3 h-3" /> {b.active ? 'Turn off' : 'Turn on'}
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      <Modal open={pricing !== null} onClose={() => setPricing(null)} title={`Test prices · ${pricing?.name ?? ''}`} size="lg">
        <div className="space-y-4">
          <p className="text-sm text-gray-600">
            Leave a box empty to use the catalog price. Prices entered here are used when a study is registered at this branch.
          </p>
          <div className="max-h-[55vh] overflow-y-auto border border-gray-100 rounded-lg divide-y divide-gray-50">
            {loadingPrices ? (
              <div className="p-6 text-center text-gray-400">Loading…</div>
            ) : testPrices.length === 0 ? (
              <div className="p-6 text-center text-gray-400">No tests in the catalog yet</div>
            ) : testPrices.map(t => (
              <div key={t.testId} className="flex items-center gap-3 px-3 py-2">
                <div className="flex-1 text-sm">
                  <div className="font-medium text-gray-900">{t.testName}</div>
                  <div className="text-xs text-gray-500">
                    {t.modality ? `${t.modality} · ` : ''}Catalog ₹{t.defaultPrice != null ? Number(t.defaultPrice).toLocaleString('en-IN') : '—'}
                  </div>
                </div>
                <span className="text-gray-500 text-sm">₹</span>
                <input type="number" min="0" step="0.01" placeholder="Catalog"
                  value={priceDraft[t.testId] ?? (t.branchPrice != null ? String(t.branchPrice) : '')}
                  onChange={e => setPriceDraft(d => ({ ...d, [t.testId]: e.target.value }))}
                  className="w-28 border border-gray-300 rounded-lg px-2 py-1.5 text-sm text-right" />
              </div>
            ))}
          </div>
          <div className="flex justify-end gap-2">
            <button onClick={() => setPricing(null)} className="btn-secondary">Cancel</button>
            <button onClick={() => savePricesMut.mutate()} disabled={savePricesMut.isPending || testPrices.length === 0} className="btn-primary">
              {savePricesMut.isPending && <Loader2 className="w-4 h-4 animate-spin" />} Save prices
            </button>
          </div>
        </div>
      </Modal>

      <Modal open={editing !== null} onClose={() => setEditing(null)} title={editing === 'new' ? 'Add branch' : 'Edit branch'}>
        <div className="space-y-4">
          <div>
            <label className="label">Branch name *</label>
            <input value={form.name} onChange={e => setForm(f => ({ ...f, name: e.target.value }))} className="input" placeholder="e.g. Vijay Nagar" />
          </div>
          <div>
            <label className="label">Address</label>
            <input value={form.address} onChange={e => setForm(f => ({ ...f, address: e.target.value }))} className="input" />
          </div>
          <div>
            <label className="label">Phone</label>
            <input value={form.phone} onChange={e => setForm(f => ({ ...f, phone: e.target.value }))} className="input" />
          </div>
          <div className="flex justify-end gap-2">
            <button onClick={() => setEditing(null)} className="btn-secondary">Cancel</button>
            <button onClick={() => saveMut.mutate()} disabled={!form.name.trim() || saveMut.isPending} className="btn-primary">
              {saveMut.isPending && <Loader2 className="w-4 h-4 animate-spin" />} Save
            </button>
          </div>
        </div>
      </Modal>
    </div>
  )
}
