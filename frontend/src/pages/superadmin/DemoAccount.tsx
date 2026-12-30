import { useEffect, useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Loader2, Copy, CheckCircle, FlaskConical, CalendarPlus, ArrowUpRight } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'
import Modal from '../../components/common/Modal'
import { useAdminPlans } from '../../utils/plans'

function errMsg(e: unknown, fallback: string) {
  return (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? fallback
}

export interface DemoPrefill {
  centerName?: string
  contactPerson?: string
  email?: string
  mobile?: string
  city?: string
  leadId?: number
}

interface Created {
  center: { name: string; code?: string; planEndDate?: string }
  adminUsername: string | null
  adminPassword: string | null
  adminEmail: string | null
  adminMobile?: string | null
  welcomeEmail?: 'QUEUED' | 'SKIPPED' | 'NOT_SET_UP' | null
}

const DAY_OPTIONS = [3, 7, 14, 30]

/** Super admin: a free demo (trial) account for a prospect, in one step. */
export function DemoAccountModal({ open, onClose, prefill }: { open: boolean; onClose: () => void; prefill?: DemoPrefill }) {
  const qc = useQueryClient()
  const { data: plans = [] } = useAdminPlans()
  const trial = plans.find(p => p.plan.code === 'TRIAL')?.plan
  const [f, setF] = useState({ centerName: '', contactPerson: '', email: '', mobile: '', city: '', days: '7', maxStudies: '', workstation: true, sendEmail: true })
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [created, setCreated] = useState<Created | null>(null)

  // Fill from the lead each time the dialog opens
  useEffect(() => {
    if (!open) return
    setCreated(null)
    setErrors({})
    setF({
      centerName: prefill?.centerName ?? '', contactPerson: prefill?.contactPerson ?? '', email: prefill?.email ?? '',
      mobile: prefill?.mobile ?? '', city: prefill?.city ?? '', days: '7', maxStudies: '', workstation: true, sendEmail: true,
    })
  }, [open, prefill])

  const set = (k: keyof typeof f) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) => {
    const v = e.target.type === 'checkbox' ? (e.target as HTMLInputElement).checked : e.target.value
    setF(x => ({ ...x, [k]: v }))
    if (errors[k]) setErrors(({ [k]: _, ...rest }) => rest)
  }

  const mut = useMutation({
    mutationFn: () => api.post<Created>('/admin/demo-accounts', { ...f, leadId: prefill?.leadId }).then(r => r.data),
    onSuccess: (r) => {
      setCreated(r)
      qc.invalidateQueries({ queryKey: ['admin-centers'] })
      qc.invalidateQueries({ queryKey: ['leads'] })
      toast.success('Demo account ready')
    },
    onError: (e) => {
      const msg = errMsg(e, 'Could not create the demo account')
      if (/mobile/i.test(msg)) setErrors({ mobile: msg })
      else if (/email/i.test(msg)) setErrors({ email: msg })
      toast.error(msg)
    },
  })

  const submit = () => {
    const e: Record<string, string> = {}
    if (!f.centerName.trim()) e.centerName = 'Enter the centre name'
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(f.email.trim())) e.email = 'Enter a valid email'
    const d = f.mobile.replace(/\D/g, '')
    if (d.length < 10 || d.length > 13) e.mobile = 'Enter a valid 10-digit mobile number'
    const days = Number(f.days)
    if (!Number.isInteger(days) || days < 1 || days > 90) e.days = '1 to 90 days'
    if (f.maxStudies && (!Number.isInteger(Number(f.maxStudies)) || Number(f.maxStudies) < 0)) e.maxStudies = 'Whole number'
    setErrors(e)
    if (Object.keys(e).length) return
    mut.mutate()
  }

  const box = (k: string) => `input ${errors[k] ? 'border-red-400 bg-red-50/40' : ''}`
  const Err = ({ k }: { k: string }) => errors[k] ? <p className="text-xs text-red-600 mt-1">{errors[k]}</p> : null
  const loginText = created ? [
    `LabNexa RIS demo for ${created.center.name}`,
    `Sign in: ${window.location.origin}/login`,
    `Email: ${created.adminEmail}`,
    created.adminMobile ? `Mobile: ${created.adminMobile}` : '',
    `Username: ${created.adminUsername}`,
    `Password: ${created.adminPassword}`,
  ].filter(Boolean).join('\n') : ''

  return (
    <Modal open={open} onClose={onClose} title={created ? 'Demo account ready' : 'New demo account'} size="md">
      {created ? (
        <div className="space-y-4">
          <div className="flex items-start gap-3 rounded-lg border border-green-200 bg-green-50 px-4 py-3 text-sm text-green-900">
            <CheckCircle className="w-5 h-5 mt-0.5 flex-shrink-0" />
            <div>
              <b>{created.center.name}</b> can sign in now. Free till {created.center.planEndDate ? new Date(created.center.planEndDate).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' }) : '—'}.
              <div className="mt-0.5 text-green-800">
                {created.welcomeEmail === 'QUEUED' ? 'Login details are on their way by email.'
                  : created.welcomeEmail === 'NOT_SET_UP' ? 'Email is not set up on the server, so share the details below yourself.'
                  : 'No email was sent. Share the details below.'}
              </div>
            </div>
          </div>
          <pre className="rounded-lg bg-gray-50 border border-gray-200 p-3 text-sm text-gray-800 whitespace-pre-wrap">{loginText}</pre>
          <div className="flex justify-end gap-2">
            <button onClick={() => navigator.clipboard?.writeText(loginText).then(() => toast.success('Copied'))} className="btn-secondary">
              <Copy className="w-4 h-4" /> Copy login details
            </button>
            <button onClick={onClose} className="btn-primary">Done</button>
          </div>
        </div>
      ) : (
        <div className="space-y-4">
          <p className="text-sm text-gray-600">
            A free account on the Trial plan{trial ? ` (${trial.maxCenters} centre, ${trial.maxRadiologists === 0 ? 'unlimited' : trial.maxRadiologists} radiologist${trial.maxRadiologists === 1 ? '' : 's'})` : ''}.
            No invoice. When the days are over they can still sign in, but new work stops until you move them to a plan.
          </p>
          <div className="grid sm:grid-cols-2 gap-3">
            <label className="block sm:col-span-2"><span className="label">Centre name</span>
              <input value={f.centerName} onChange={set('centerName')} className={box('centerName')} placeholder="ABC Diagnostics" autoFocus /><Err k="centerName" /></label>
            <label className="block"><span className="label">Contact person</span>
              <input value={f.contactPerson} onChange={set('contactPerson')} className="input" placeholder="Dr. Mehta" /></label>
            <label className="block"><span className="label">City</span>
              <input value={f.city} onChange={set('city')} className="input" /></label>
            <label className="block"><span className="label">Email (login)</span>
              <input type="email" value={f.email} onChange={set('email')} className={box('email')} /><Err k="email" /></label>
            <label className="block"><span className="label">Mobile (login)</span>
              <input value={f.mobile} onChange={set('mobile')} inputMode="tel" className={box('mobile')} /><Err k="mobile" /></label>
            <label className="block"><span className="label">Demo length</span>
              <select value={DAY_OPTIONS.includes(Number(f.days)) ? f.days : 'other'} onChange={e => setF(x => ({ ...x, days: e.target.value === 'other' ? '10' : e.target.value }))} className="input">
                {DAY_OPTIONS.map(d => <option key={d} value={d}>{d} days</option>)}
                <option value="other">Other…</option>
              </select>
              {!DAY_OPTIONS.includes(Number(f.days)) && <input value={f.days} onChange={set('days')} inputMode="numeric" className={`${box('days')} mt-2`} />}
              <Err k="days" /></label>
            <label className="block"><span className="label">Studies allowed</span>
              <input value={f.maxStudies} onChange={set('maxStudies')} inputMode="numeric" className={box('maxStudies')}
                placeholder={trial ? String(trial.maxStudiesPerMonth) : '100'} />
              {errors.maxStudies ? <Err k="maxStudies" /> : <p className="text-xs text-gray-400 mt-1">Blank = Trial plan's limit</p>}</label>
          </div>
          <label className="flex items-center gap-2 text-sm text-gray-700"><input type="checkbox" checked={f.workstation} onChange={set('workstation')} /> Include the DICOM viewer (workstation)</label>
          <label className="flex items-center gap-2 text-sm text-gray-700"><input type="checkbox" checked={f.sendEmail} onChange={set('sendEmail')} /> Email the login details from hello@labnexa.in</label>
          <div className="flex justify-end gap-2 pt-1">
            <button onClick={onClose} className="btn-secondary">Cancel</button>
            <button onClick={submit} disabled={mut.isPending} className="btn-primary">
              {mut.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <FlaskConical className="w-4 h-4" />} Create demo account
            </button>
          </div>
        </div>
      )}
    </Modal>
  )
}

interface DemoCenter { id: number; name: string; planEndDate?: string | null }

/** More days for a running demo. */
export function ExtendDemoModal({ center, onClose }: { center: DemoCenter | null; onClose: () => void }) {
  const qc = useQueryClient()
  const [days, setDays] = useState('7')
  const mut = useMutation({
    mutationFn: () => api.post(`/admin/centers/${center!.id}/demo/extend`, { days }),
    onSuccess: () => { toast.success('Demo extended'); qc.invalidateQueries({ queryKey: ['admin-centers'] }); onClose() },
    onError: (e) => toast.error(errMsg(e, 'Could not extend the demo')),
  })
  return (
    <Modal open={!!center} onClose={onClose} title={`Extend demo: ${center?.name ?? ''}`} size="sm">
      <div className="space-y-4">
        <label className="block"><span className="label">Add days</span>
          <select value={days} onChange={e => setDays(e.target.value)} className="input">
            {[3, 7, 14, 30].map(d => <option key={d} value={d}>{d} days</option>)}
          </select>
          <p className="text-xs text-gray-400 mt-1">Added to the current end date, or from today if it has ended.</p>
        </label>
        <div className="flex justify-end gap-2">
          <button onClick={onClose} className="btn-secondary">Cancel</button>
          <button onClick={() => mut.mutate()} disabled={mut.isPending} className="btn-primary">
            {mut.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <CalendarPlus className="w-4 h-4" />} Extend
          </button>
        </div>
      </div>
    </Modal>
  )
}

/** Demo to paid plan: first invoice and payment email; new work waits for the payment. */
export function ConvertDemoModal({ center, onClose }: { center: DemoCenter | null; onClose: () => void }) {
  const qc = useQueryClient()
  const { data: plans = [] } = useAdminPlans()
  const offered = plans.map(r => r.plan).filter(p => p.active && p.code !== 'TRIAL' && p.code !== 'CUSTOM')
  const [plan, setPlan] = useState('')
  const [months, setMonths] = useState('1')
  const [workstation, setWorkstation] = useState(true)
  const [sendEmail, setSendEmail] = useState(true)
  const chosen = offered.find(p => p.code === (plan || offered[0]?.code))
  const mut = useMutation({
    mutationFn: () => api.post(`/admin/centers/${center!.id}/demo/convert`, { plan: chosen?.code, months, workstation, sendEmail })
      .then(r => r.data as { invoiceNo: string; total: number; emailed?: boolean }),
    onSuccess: (r) => {
      toast.success(`Moved to ${chosen?.label}. Invoice ${r.invoiceNo}${r.emailed ? ' emailed with the payment link' : ''}.`)
      qc.invalidateQueries({ queryKey: ['admin-centers'] })
      qc.invalidateQueries({ queryKey: ['admin-invoices'] })
      onClose()
    },
    onError: (e) => toast.error(errMsg(e, 'Could not move the demo to a plan')),
  })
  return (
    <Modal open={!!center} onClose={onClose} title={`Move ${center?.name ?? ''} to a paid plan`} size="sm">
      <div className="space-y-4">
        <label className="block"><span className="label">Plan</span>
          <select value={chosen?.code ?? ''} onChange={e => setPlan(e.target.value)} className="input">
            {offered.map(p => <option key={p.code} value={p.code}>{p.label} · ₹{Number(p.monthlyPrice).toLocaleString('en-IN')}/mo</option>)}
          </select>
        </label>
        <label className="block"><span className="label">Months</span>
          <select value={months} onChange={e => setMonths(e.target.value)} className="input">
            {[1, 3, 6, 12].map(m => <option key={m} value={m}>{m} month{m === 1 ? '' : 's'}</option>)}
          </select>
        </label>
        <label className="flex items-center gap-2 text-sm text-gray-700"><input type="checkbox" checked={workstation} onChange={e => setWorkstation(e.target.checked)} /> Workstation (one-time installation charge)</label>
        <label className="flex items-center gap-2 text-sm text-gray-700"><input type="checkbox" checked={sendEmail} onChange={e => setSendEmail(e.target.checked)} /> Email the invoice and payment link</label>
        {chosen && (
          <p className="text-sm text-gray-600 rounded-lg bg-gray-50 border border-gray-200 px-3 py-2">
            Plan from today for {months} month{months === '1' ? '' : 's'}: about <b>₹{(Number(chosen.monthlyPrice) * Number(months)).toLocaleString('en-IN')}</b> plus one-time charges and GST, if set.
            New work is paused until the invoice is paid. All demo data stays.
          </p>
        )}
        <div className="flex justify-end gap-2">
          <button onClick={onClose} className="btn-secondary">Cancel</button>
          <button onClick={() => mut.mutate()} disabled={mut.isPending || !chosen} className="btn-primary">
            {mut.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <ArrowUpRight className="w-4 h-4" />} Move to plan
          </button>
        </div>
      </div>
    </Modal>
  )
}
