import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Plus, Pencil, Trash2, Loader2, EyeOff } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'
import Modal from '../../components/common/Modal'
import type { SubscriptionPlan } from '../../types'
import { useAdminPlans } from '../../utils/plans'

function errMsg(e: unknown, fallback: string) {
  return (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? fallback
}

const inr = (v: number | string | null | undefined) => `₹${Number(v ?? 0).toLocaleString('en-IN', { maximumFractionDigits: 2 })}`

interface Draft {
  code: string
  label: string
  description: string
  monthlyPrice: string
  extraStudyPrice: string
  maxStudiesPerMonth: string
  maxCenters: string
  maxRadiologists: string
  unlimitedRads: boolean
  defaultDays: string
  features: string
  active: boolean
  sortOrder: string
}

const empty: Draft = {
  code: '', label: '', description: '', monthlyPrice: '', extraStudyPrice: '0', maxStudiesPerMonth: '500',
  maxCenters: '1', maxRadiologists: '2', unlimitedRads: false, defaultDays: '30', features: '', active: true, sortOrder: '',
}

const toDraft = (p: SubscriptionPlan): Draft => ({
  code: p.code, label: p.label, description: p.description ?? '',
  monthlyPrice: String(Number(p.monthlyPrice)), extraStudyPrice: String(Number(p.extraStudyPrice)),
  maxStudiesPerMonth: String(p.maxStudiesPerMonth), maxCenters: String(p.maxCenters),
  maxRadiologists: p.maxRadiologists === 0 ? '5' : String(p.maxRadiologists), unlimitedRads: p.maxRadiologists === 0,
  defaultDays: String(p.defaultDays), features: p.features ?? '', active: p.active, sortOrder: String(p.sortOrder),
})

/** Pricing page: the plans centres can be put on. Create, edit, hide or delete. */
export default function PlanManager() {
  const qc = useQueryClient()
  const { data: rows = [], isLoading } = useAdminPlans()
  const [editing, setEditing] = useState<SubscriptionPlan | 'new' | null>(null)
  const [d, setD] = useState<Draft>(empty)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [deleting, setDeleting] = useState<SubscriptionPlan | null>(null)

  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['admin-plans'] })
    qc.invalidateQueries({ queryKey: ['admin-pricing'] })
  }

  const open = (p: SubscriptionPlan | 'new') => {
    setEditing(p)
    setD(p === 'new' ? empty : toDraft(p))
    setErrors({})
  }
  const set = (k: keyof Draft) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => {
    const v = e.target.type === 'checkbox' ? (e.target as HTMLInputElement).checked : e.target.value
    setD(x => ({ ...x, [k]: v }))
    if (errors[k]) setErrors(({ [k]: _, ...rest }) => rest)
  }

  const isCustom = editing !== 'new' && editing?.code === 'CUSTOM'
  const isTrial = editing !== 'new' && editing?.code === 'TRIAL'

  const saveMut = useMutation({
    mutationFn: () => {
      const body = {
        code: editing === 'new' ? (d.code.trim() || undefined) : undefined,
        label: d.label.trim(),
        description: d.description.trim(),
        monthlyPrice: d.monthlyPrice,
        extraStudyPrice: d.extraStudyPrice || '0',
        maxStudiesPerMonth: d.maxStudiesPerMonth,
        maxCenters: d.maxCenters,
        maxRadiologists: d.unlimitedRads ? '0' : d.maxRadiologists,
        defaultDays: d.defaultDays,
        features: d.features,
        active: d.active,
        sortOrder: d.sortOrder || undefined,
      }
      return editing === 'new' ? api.post('/admin/plans', body) : api.put(`/admin/plans/${(editing as SubscriptionPlan).code}`, body)
    },
    onSuccess: () => {
      toast.success(editing === 'new' ? 'Plan created' : 'Plan saved')
      setEditing(null)
      refresh()
    },
    onError: (e) => toast.error(errMsg(e, 'Could not save the plan')),
  })
  const delMut = useMutation({
    mutationFn: (code: string) => api.delete(`/admin/plans/${code}`),
    onSuccess: () => { toast.success('Plan deleted'); setDeleting(null); refresh() },
    onError: (e) => { toast.error(errMsg(e, 'Could not delete the plan')); setDeleting(null) },
  })

  const submit = () => {
    const e: Record<string, string> = {}
    const num = (v: string) => v.trim() !== '' && !isNaN(Number(v))
    if (!d.label.trim()) e.label = 'Enter the plan name'
    if (!isCustom) {
      if (!num(d.monthlyPrice) || Number(d.monthlyPrice) < 0) e.monthlyPrice = 'Enter the monthly price (0 or more)'
      if (!num(d.extraStudyPrice) || Number(d.extraStudyPrice) < 0) e.extraStudyPrice = 'Enter 0 or more'
    }
    if (!num(d.maxStudiesPerMonth) || !Number.isInteger(Number(d.maxStudiesPerMonth)) || Number(d.maxStudiesPerMonth) < 0) e.maxStudiesPerMonth = 'Whole number, 0 for no limit'
    if (!num(d.maxCenters) || !Number.isInteger(Number(d.maxCenters)) || Number(d.maxCenters) < 1) e.maxCenters = 'At least 1'
    if (!d.unlimitedRads && (!num(d.maxRadiologists) || !Number.isInteger(Number(d.maxRadiologists)) || Number(d.maxRadiologists) < 1)) e.maxRadiologists = 'At least 1, or tick unlimited'
    if (!num(d.defaultDays) || Number(d.defaultDays) < 1) e.defaultDays = 'At least 1 day'
    setErrors(e)
    if (Object.keys(e).length) { toast.error('Please fix the fields marked in red'); return }
    saveMut.mutate()
  }

  const field = (k: keyof Draft, label: string, props: React.InputHTMLAttributes<HTMLInputElement> = {}, hint?: string) => (
    <label className="block">
      <span className="label">{label}</span>
      <input value={d[k] as string} onChange={set(k)} className={`input ${errors[k] ? 'border-red-400 bg-red-50/40' : ''}`} {...props} />
      {errors[k] ? <p className="text-xs text-red-600 mt-1">{errors[k]}</p> : hint && <p className="text-xs text-gray-400 mt-1">{hint}</p>}
    </label>
  )

  return (
    <div className="bg-white rounded-xl border border-gray-200">
      <div className="px-5 py-4 flex items-center justify-between border-b border-gray-100">
        <div>
          <div className="text-sm font-semibold text-gray-900">Plans</div>
          <div className="text-xs text-gray-500">What centres can buy. New prices apply from the next invoice or renewal. Centre and radiologist limits apply right away; each centre keeps its own study limit (edit it on the centre).</div>
        </div>
        <button onClick={() => open('new')} className="btn-primary text-sm"><Plus className="w-4 h-4" /> New plan</button>
      </div>
      {isLoading ? (
        <div className="p-8 text-center text-gray-400">Loading…</div>
      ) : (
        <div className="divide-y divide-gray-100">
          {rows.map(({ plan: p, centers }) => (
            <div key={p.code} className={`px-5 py-4 flex items-start gap-4 ${p.active ? '' : 'bg-gray-50/70'}`}>
              <div className="flex-1 min-w-0">
                <div className="flex items-center gap-2 flex-wrap">
                  <span className="text-sm font-semibold text-gray-900">{p.label}</span>
                  <code className="text-[11px] text-gray-400">{p.code}</code>
                  {!p.active && <span className="inline-flex items-center gap-1 text-[11px] font-medium text-gray-500 bg-gray-100 rounded-full px-2 py-0.5"><EyeOff className="w-3 h-3" /> Hidden</span>}
                  {centers > 0 && <span className="text-[11px] text-gray-500">{centers} centre{centers === 1 ? '' : 's'}</span>}
                </div>
                {p.description && <div className="text-xs text-gray-500 mt-0.5">{p.description}</div>}
                <div className="text-xs text-gray-500 mt-1">
                  {p.code === 'CUSTOM' ? 'Price and limits set on each centre'
                    : <>
                        {p.maxStudiesPerMonth > 0 ? `${p.maxStudiesPerMonth.toLocaleString('en-IN')} studies/month` : 'No study limit'}
                        {' · '}{p.maxCenters} centre{p.maxCenters === 1 ? '' : 's'}
                        {' · '}{p.maxRadiologists === 0 ? 'unlimited radiologists' : `${p.maxRadiologists} radiologist${p.maxRadiologists === 1 ? '' : 's'}`}
                        {' · '}{p.defaultDays}-day period
                      </>}
                </div>
              </div>
              {p.code !== 'CUSTOM' && (
                <div className="text-right whitespace-nowrap">
                  <div className="text-sm font-semibold text-gray-900 tabular-nums">{inr(p.monthlyPrice)}<span className="text-xs font-normal text-gray-500">/mo</span></div>
                  <div className="text-xs text-gray-500">extra study {inr(p.extraStudyPrice)}</div>
                </div>
              )}
              <div className="flex items-center gap-3 pt-0.5">
                <button title="Edit plan" onClick={() => open(p)} className="text-gray-500 hover:text-primary-700"><Pencil className="w-4 h-4" /></button>
                {!p.systemPlan && centers === 0 && (
                  <button title="Delete plan" onClick={() => setDeleting(p)} className="text-gray-400 hover:text-red-600"><Trash2 className="w-4 h-4" /></button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      <Modal open={!!editing} onClose={() => setEditing(null)} title={editing === 'new' ? 'New plan' : `Edit ${(editing as SubscriptionPlan | null)?.label ?? ''}`} size="lg">
        <div className="space-y-4">
          <div className="grid sm:grid-cols-2 gap-3">
            {field('label', 'Plan name', { placeholder: 'e.g. Growth', maxLength: 60, autoFocus: true })}
            {editing === 'new'
              ? field('code', 'Code (optional)', { placeholder: 'GROWTH', maxLength: 30 }, 'Made from the name if left blank. It cannot be changed later.')
              : <div><span className="label">Code</span><div className="input bg-gray-50 text-gray-500">{(editing as SubscriptionPlan | null)?.code}</div></div>}
          </div>
          {field('description', 'Short description', { placeholder: 'e.g. For centres doing about 500 studies a month', maxLength: 300 })}

          {!isCustom && (
            <div className="grid sm:grid-cols-2 gap-3">
              {field('monthlyPrice', 'Monthly price (₹)', { inputMode: 'decimal', placeholder: '4500' })}
              {field('extraStudyPrice', 'Price per extra study (₹)', { inputMode: 'decimal' }, 'Above the monthly limit. 0 = new studies stop at the limit.')}
            </div>
          )}
          <div className="grid sm:grid-cols-3 gap-3">
            {field('maxStudiesPerMonth', 'Studies per month', { inputMode: 'numeric' }, '0 = no limit')}
            {field('maxCenters', 'Centres / branches', { inputMode: 'numeric' })}
            <div>
              {field('maxRadiologists', 'Radiologists', { inputMode: 'numeric', disabled: d.unlimitedRads })}
              <label className="mt-1.5 flex items-center gap-2 text-xs text-gray-600">
                <input type="checkbox" checked={d.unlimitedRads} onChange={set('unlimitedRads')} /> Unlimited
              </label>
            </div>
          </div>
          <div className="grid sm:grid-cols-2 gap-3">
            {field('defaultDays', 'Days per period', { inputMode: 'numeric' }, 'Usually 30. Renewal invoices use the same length.')}
            {field('sortOrder', 'Order on the page', { inputMode: 'numeric', placeholder: 'automatic' }, 'Lower numbers show first.')}
          </div>
          <label className="block">
            <span className="label">Features <span className="text-gray-400 font-normal">(one per line, shown on the plan card)</span></span>
            <textarea value={d.features} onChange={set('features')} rows={4} className="input" placeholder={'Workstation reporting\nWhatsApp report delivery\nPriority support'} />
          </label>
          {!isTrial && (
            <label className="flex items-start gap-2 text-sm text-gray-700">
              <input type="checkbox" className="mt-0.5" checked={d.active} onChange={set('active')} />
              <span>Offer to centres<span className="block text-xs text-gray-500">Turn off to hide it from new centres and plan changes. Centres already on it stay on it.</span></span>
            </label>
          )}
          <div className="flex justify-end gap-2 pt-2">
            <button onClick={() => setEditing(null)} className="btn-secondary">Cancel</button>
            <button onClick={submit} disabled={saveMut.isPending} className="btn-primary">
              {saveMut.isPending && <Loader2 className="w-4 h-4 animate-spin" />} {editing === 'new' ? 'Create plan' : 'Save plan'}
            </button>
          </div>
        </div>
      </Modal>

      <Modal open={!!deleting} onClose={() => setDeleting(null)} title={`Delete ${deleting?.label ?? ''}?`} size="sm">
        {deleting && (
          <div className="space-y-4">
            <p className="text-sm text-gray-600">No centre is on this plan. Deleting removes it from the list for good.</p>
            <div className="flex justify-end gap-2">
              <button onClick={() => setDeleting(null)} className="btn-secondary">Cancel</button>
              <button onClick={() => delMut.mutate(deleting.code)} disabled={delMut.isPending} className="btn-danger inline-flex items-center gap-1.5">
                {delMut.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <Trash2 className="w-4 h-4" />} Delete plan
              </button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  )
}
