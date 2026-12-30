import { useState, useEffect, useRef } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import {
  ArrowLeft, Save, Upload, X, Users, Activity,
  TrendingUp, Calendar, Loader2, Building2, CheckCircle,
  KeyRound, Copy, Eye, EyeOff, ShieldCheck, RefreshCw
} from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'
import { CenterDetail, CenterPlan, SubscriptionStatus, PriceMap, StorageRetention, RETENTION_LABEL, RETENTION_OFFERED } from '../../types'
import { fmtDateTime } from '../../utils/date'
import { generatePassword } from '../../utils/password'
import { useAdminPlans } from '../../utils/plans'


const SUB_STATUSES: SubscriptionStatus[] = ['ACTIVE', 'EXPIRED', 'SUSPENDED']

/** yyyy-mm-dd in local time, for <input type="date"> */
function todayIso(): string {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

function addDaysIso(iso: string, days: number): string {
  const [y, m, d] = iso.split('-').map(Number)
  const dt = new Date(y, m - 1, d + days)
  return `${dt.getFullYear()}-${String(dt.getMonth() + 1).padStart(2, '0')}-${String(dt.getDate()).padStart(2, '0')}`
}




interface CreatedCenterResponse {
  center: CenterDetail
  adminCreated: boolean
  adminUsername: string | null
  adminPassword: string | null
  adminFullName: string | null
  adminEmail: string | null
  invoiceNo?: string | null
  welcomeEmail?: 'QUEUED' | 'SKIPPED' | 'NOT_SET_UP' | null
}

function CredentialsDialog({ data, onClose }: { data: CreatedCenterResponse; onClose: () => void }) {
  const [showPass, setShowPass] = useState(false)

  const copy = (text: string, label: string) => {
    navigator.clipboard.writeText(text)
    toast.success(`${label} copied`)
  }

  return (
    <div className="fixed inset-0 z-50 bg-black/60 flex items-center justify-center p-4">
      <div className="bg-white rounded-2xl shadow-2xl w-full max-w-md">
        {/* Header */}
        <div className="p-6 border-b flex items-center gap-3">
          <div className="w-10 h-10 bg-green-100 rounded-xl flex items-center justify-center">
            <ShieldCheck className="w-5 h-5 text-green-600" />
          </div>
          <div>
            <h2 className="font-bold text-gray-900">Center Created!</h2>
            <p className="text-sm text-gray-500">{data.center.name}</p>
          </div>
        </div>

        {/* Credentials */}
        {data.adminCreated ? (
          <div className="p-6 space-y-4">
            <p className="text-sm text-gray-600 bg-amber-50 border border-amber-200 rounded-lg p-3">
              ⚠️ Save these credentials now — the password won't be shown again.
            </p>

            {[
              { label: 'Username',  value: data.adminUsername ?? '', type: 'text' },
              { label: 'Full Name', value: data.adminFullName ?? '', type: 'text' },
              { label: 'Email',     value: data.adminEmail    ?? '', type: 'text' },
            ].map(({ label, value }) => value && (
              <div key={label}>
                <label className="block text-xs font-medium text-gray-500 mb-1">{label}</label>
                <div className="flex items-center gap-2 bg-gray-50 border border-gray-200 rounded-lg px-3 py-2">
                  <span className="flex-1 text-sm font-mono text-gray-800">{value}</span>
                  <button onClick={() => copy(value, label)} className="text-gray-400 hover:text-primary-600">
                    <Copy className="w-4 h-4" />
                  </button>
                </div>
              </div>
            ))}

            <div>
              <label className="block text-xs font-medium text-gray-500 mb-1">Password</label>
              <div className="flex items-center gap-2 bg-gray-50 border border-gray-200 rounded-lg px-3 py-2">
                <span className="flex-1 text-sm font-mono text-gray-800">
                  {showPass ? data.adminPassword : '••••••••'}
                </span>
                <button onClick={() => setShowPass(v => !v)} className="text-gray-400 hover:text-gray-600">
                  {showPass ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
                <button onClick={() => copy(data.adminPassword ?? '', 'Password')} className="text-gray-400 hover:text-primary-600">
                  <Copy className="w-4 h-4" />
                </button>
              </div>
            </div>

            <div className="bg-primary-50 border border-primary-100 rounded-lg p-3 text-xs text-primary-700 space-y-1">
              <div><strong>Role:</strong> Center Admin. Signs in at <strong>{window.location.origin}</strong> with email, mobile or username.</div>
              {data.invoiceNo && <div><strong>Invoice:</strong> {data.invoiceNo} created (Invoices page).</div>}
              {data.welcomeEmail === 'QUEUED' && <div><strong>Welcome email</strong> with sign-in, plan and invoice is on its way to {data.adminEmail}.</div>}
              {data.welcomeEmail === 'NOT_SET_UP' && <div className="text-amber-700"><strong>Welcome email not sent:</strong> email (SMTP) is not set up on the server yet. Share these details yourself.</div>}
            </div>
          </div>
        ) : (
          <div className="p-6">
            <p className="text-sm text-gray-600">
              Center was created without an admin account. You can add users later from the Users section.
            </p>
          </div>
        )}

        <div className="px-6 pb-6">
          <button onClick={onClose} className="btn-primary w-full justify-center">
            Done
          </button>
        </div>
      </div>
    </div>
  )
}

export default function CenterForm() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const qc = useQueryClient()
  const isEdit = !!id
  const fileRef = useRef<HTMLInputElement>(null)
  const [logoPreview, setLogoPreview] = useState<string | null>(null)
  const [logoFile, setLogoFile] = useState<File | null>(null)
  const [createdData, setCreatedData] = useState<CreatedCenterResponse | null>(null)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [showAdminPass, setShowAdminPass] = useState(false)

  const [form, setForm] = useState({
    name: '', address: '', phone: '', email: '', website: '',
    contactPerson: '', city: '', state: '', pincode: '', notes: '',
    plan: 'STARTER' as CenterPlan,
    subscriptionStatus: 'ACTIVE' as SubscriptionStatus,
    planStartDate: isEdit ? '' : todayIso(),
    planEndDate: isEdit ? '' : addDaysIso(todayIso(), 30),
    maxStudiesPerMonth: 300,
    workstationEnabled: true,
    extraBranches: 0,
    extraRadiologists: 0,
    storageRetention: 'DAYS_10' as StorageRetention,
    customPlanPrice: 0,
    customWorkstationPrice: 0,
    customExtraStudyPrice: 0,
    customMaxCenters: 20,
    customMaxRadiologists: 0,
  })

  const [adminForm, setAdminForm] = useState({
    adminMobile: '',
    adminFullName: '',
    adminEmail: '',
    adminPassword: '',
  })
  const [sendWelcome, setSendWelcome] = useState(true)
  const [emailPassword, setEmailPassword] = useState(true)

  const { data: prices } = useQuery<PriceMap>({
    queryKey: ['admin-pricing'],
    queryFn: () => api.get('/admin/pricing').then(r => r.data),
  })
  // Plans come from the Pricing page (super admin can add or change them)
  const { data: planRows = [] } = useAdminPlans()
  const planList = planRows.map(r => r.plan)
  const planOf = (code: string) => planList.find(p => p.code === code)
  const PLANS = planList
    .filter(p => (p.active && p.code !== 'TRIAL') || p.code === form.plan)
    .map(p => ({ value: p.code, label: p.label, desc: p.description ?? '' }))
  const PLAN_CENTERS: Record<string, number> = Object.fromEntries(planList.map(p => [p.code, p.maxCenters]))
  const PLAN_RADIOLOGISTS: Record<string, string> = Object.fromEntries(planList.map(p => [p.code,
    p.code === 'CUSTOM' ? 'radiologists as agreed'
      : p.maxRadiologists === 0 ? 'Unlimited radiologists' : `${p.maxRadiologists} radiologist${p.maxRadiologists === 1 ? '' : 's'}`]))
  const PLAN_MAX: Record<string, number> = Object.fromEntries(planList.map(p => [p.code, p.maxStudiesPerMonth]))
  const isCustom = form.plan === 'CUSTOM'
  const planPrice = isCustom ? form.customPlanPrice : Number(prices?.[form.plan] ?? 0)
  const installPrice = Number(prices?.WORKSTATION_INSTALLATION ?? 0)
  const includedCenters = isCustom ? form.customMaxCenters : PLAN_CENTERS[form.plan]
  const unlimitedRads = isCustom ? form.customMaxRadiologists === 0 : planOf(form.plan)?.maxRadiologists === 0
  const centerPrice = Number(prices?.ADDON_EXTRA_CENTER ?? 0)
  const radPrice = Number(prices?.ADDON_EXTRA_RADIOLOGIST ?? 0)
  const monthlyTotal = planPrice
    + (unlimitedRads ? 0 : radPrice * form.extraRadiologists)
  const oneTimeTotal = (form.workstationEnabled ? installPrice : 0) + centerPrice * form.extraBranches

  const { data: center } = useQuery<CenterDetail>({
    queryKey: ['admin-center', id],
    queryFn: () => api.get(`/admin/centers/${id}`).then(r => r.data),
    enabled: isEdit,
  })

  useEffect(() => {
    if (center) {
      setForm({
        name: center.name,
        address: center.address ?? '',
        phone: center.phone ?? '',
        email: center.email ?? '',
        website: center.website ?? '',
        contactPerson: center.contactPerson ?? '',
        city: center.city ?? '',
        state: center.state ?? '',
        pincode: center.pincode ?? '',
        notes: center.notes ?? '',
        plan: center.plan,
        subscriptionStatus: center.subscriptionStatus,
        planStartDate: center.planStartDate ? center.planStartDate.substring(0, 10) : '',
        planEndDate: center.planEndDate ? center.planEndDate.substring(0, 10) : '',
        maxStudiesPerMonth: center.maxStudiesPerMonth,
        workstationEnabled: center.workstationEnabled !== false,
        extraBranches: center.extraBranches ?? 0,
        extraRadiologists: center.extraRadiologists ?? 0,
        storageRetention: (center.storageRetention ?? 'DAYS_10') as StorageRetention,
        customPlanPrice: Number(center.customPlanPrice ?? 0),
        customWorkstationPrice: Number(center.customWorkstationPrice ?? 0),
        customExtraStudyPrice: Number(center.customExtraStudyPrice ?? 0),
        customMaxCenters: center.customMaxCenters ?? 20,
        customMaxRadiologists: center.customMaxRadiologists ?? 0,
      })
      if (center.logoUrl) setLogoPreview(center.logoUrl)
    }
  }, [center])

  const saveMutation = useMutation({
    mutationFn: async () => {
      const payload = {
        ...form,
        planStartDate: form.planStartDate ? `${form.planStartDate}T00:00:00` : null,
        planEndDate:   form.planEndDate   ? `${form.planEndDate}T23:59:59`   : null,
        ...(isEdit ? {} : { ...adminForm, sendWelcomeEmail: sendWelcome, emailPassword: sendWelcome && emailPassword }),
      }
      if (isEdit) {
        const center = await api.put(`/admin/centers/${id}`, payload).then(r => r.data)
        return { center, adminCreated: false, adminUsername: null, adminPassword: null, adminFullName: null, adminEmail: null } as CreatedCenterResponse
      }
      return api.post('/admin/centers', payload).then(r => r.data) as Promise<CreatedCenterResponse>
    },
    onSuccess: async (result: CreatedCenterResponse) => {
      const centerId = result.center?.id ?? id
      if (logoFile && centerId) {
        const fd = new FormData()
        fd.append('file', logoFile)
        await api.post(`/admin/centers/${centerId}/logo`, fd, {
          headers: { 'Content-Type': 'multipart/form-data' }
        })
      }
      qc.invalidateQueries({ queryKey: ['admin-centers'] })
      qc.invalidateQueries({ queryKey: ['admin-stats'] })

      if (isEdit) {
        toast.success('Center updated')
        navigate('/admin/centers')
      } else {
        setCreatedData(result)
      }
    },
    onError: (e: { response?: { status?: number; data?: { message?: string; fieldErrors?: Record<string, string> } } }) => {
      const data = e?.response?.data
      // Server checks (e.g. email or mobile already registered) show on the field too
      const fe: Record<string, string> = { ...(data?.fieldErrors ?? {}) }
      const msg = data?.message ?? ''
      if (!Object.keys(fe).length) {
        if (/mobile/i.test(msg)) fe.adminMobile = msg
        else if (/email/i.test(msg) && /registered|in use/i.test(msg)) fe.adminEmail = msg
      }
      showErrors(fe, msg || (e?.response ? `Could not save (error ${e.response.status}).` : 'Could not reach the server. Check your connection.'))
    },
  })

  const set = (k: keyof typeof form) =>
    (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => {
      setForm(f => ({ ...f, [k]: e.target.value }))
      if (errors[k as string]) setErrors(({ [k as string]: _, ...rest }) => rest)
    }

  const setAdmin = (k: keyof typeof adminForm) =>
    (e: React.ChangeEvent<HTMLInputElement>) => {
      setAdminForm(f => ({ ...f, [k]: e.target.value }))
      if (errors[k]) setErrors(({ [k]: _, ...rest }) => rest)
    }

  const handlePlanChange = (plan: CenterPlan) => {
    setForm(f => ({
      ...f,
      plan,
      maxStudiesPerMonth: PLAN_MAX[plan] ?? f.maxStudiesPerMonth,
      // New center: fill the plan period so it is never left open-ended (dates stay editable)
      ...(!isEdit ? {
        planStartDate: f.planStartDate || todayIso(),
        planEndDate: f.planEndDate || addDaysIso(f.planStartDate || todayIso(), planOf(plan)?.defaultDays ?? 30),
        subscriptionStatus: 'ACTIVE' as SubscriptionStatus,
      } : {}),
    }))
  }

  const handleLogoChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    if (!file) return
    setLogoFile(file)
    const reader = new FileReader()
    reader.onload = ev => setLogoPreview(ev.target?.result as string)
    reader.readAsDataURL(file)
  }

  const inputCls = 'w-full px-3 py-2 text-sm border border-gray-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-primary-500 focus:border-primary-500'
  // Red border on a field with an error
  const cls = (k: string) => errors[k]
    ? inputCls.replace('border-gray-200', 'border-red-400') + ' bg-red-50/40'
    : inputCls
  const FieldErr = ({ k }: { k: string }) => errors[k]
    ? <p className="text-xs text-red-600 mt-1" role="alert">{errors[k]}</p> : null

  /** Checks in the browser first, so mistakes show next to the field before anything is sent. */
  const validate = (): Record<string, string> => {
    const e: Record<string, string> = {}
    const emailOk = (v: string) => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v.trim())
    if (!form.name.trim()) e.name = 'Enter the centre name'
    if (form.email && !emailOk(form.email)) e.email = 'Enter a valid centre email'
    if (form.planStartDate && form.planEndDate && form.planEndDate < form.planStartDate) e.planEndDate = 'End date must be on or after the start date'
    if (!isEdit) {
      if (!adminForm.adminEmail.trim()) e.adminEmail = "Enter the admin's email"
      else if (!emailOk(adminForm.adminEmail)) e.adminEmail = 'Enter a valid admin email'
      const digits = adminForm.adminMobile.replace(/\D/g, '')
      if (!adminForm.adminMobile.trim()) e.adminMobile = "Enter the admin's mobile number"
      else if (digits.length < 10 || digits.length > 13) e.adminMobile = 'Enter a valid 10-digit mobile number'
      if (adminForm.adminPassword && adminForm.adminPassword.length < 8) e.adminPassword = 'Use at least 8 characters, or leave blank to generate one'
    }
    return e
  }

  const showErrors = (e: Record<string, string>, fallback?: string) => {
    setErrors(e)
    const keys = Object.keys(e)
    if (keys.length) {
      toast.error(keys.length === 1 ? e[keys[0]] : `Please fix ${keys.length} fields marked in red`)
      document.getElementById(`f-${keys[0]}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' })
      ;(document.getElementById(`f-${keys[0]}`) as HTMLInputElement | null)?.focus({ preventScroll: true })
    } else if (fallback) {
      toast.error(fallback)
    }
  }

  const submit = () => {
    const e = validate()
    if (Object.keys(e).length) { showErrors(e); return }
    setErrors({})
    saveMutation.mutate()
  }

  return (
    <div>
      {createdData && (
        <CredentialsDialog data={createdData} onClose={() => navigate('/admin/centers')} />
      )}

      <div className="page-header">
        <div className="flex items-center gap-3">
          <button onClick={() => navigate('/admin/centers')} className="btn-secondary p-2">
            <ArrowLeft className="w-4 h-4" />
          </button>
          <div>
            <h1 className="page-title">{isEdit ? 'Edit Center' : 'Add New Center'}</h1>
            {isEdit && center && (
              <p className="text-gray-500 text-sm mt-0.5">
                {center.totalPatients} patients · {center.totalStudies} studies · {center.totalUsers} users
              </p>
            )}
          </div>
        </div>
        <button onClick={submit} disabled={saveMutation.isPending}
          className="btn-primary">
          {saveMutation.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <Save className="w-4 h-4" />}
          {isEdit ? 'Save Changes' : 'Create Center'}
        </button>
      </div>

      <div className="grid grid-cols-3 gap-6">
        {/* Left: main form */}
        <div className="col-span-2 space-y-6">

          {/* Basic Info */}
          <div className="card p-6">
            <h2 className="font-semibold text-gray-800 mb-4 flex items-center gap-2">
              <Building2 className="w-4 h-4 text-primary-500" /> Center Details
            </h2>
            <div className="grid grid-cols-2 gap-4">
              <div className="col-span-2">
                <label className="block text-xs font-medium text-gray-600 mb-1">Center Name *</label>
                <input id="f-name" value={form.name} onChange={set('name')} placeholder="ABC Diagnostic Center"
                  className={cls('name')} />
                <FieldErr k="name" />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Contact Person</label>
                <input value={form.contactPerson} onChange={set('contactPerson')} placeholder="Dr. John Doe"
                  className={inputCls} />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Phone</label>
                <input value={form.phone} onChange={set('phone')} placeholder="+91-9876543210"
                  className={inputCls} />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Email</label>
                <input id="f-email" value={form.email} onChange={set('email')} type="email" placeholder="center@example.com"
                  className={cls('email')} />
                <FieldErr k="email" />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Website</label>
                <input value={form.website} onChange={set('website')} placeholder="https://center.com"
                  className={inputCls} />
              </div>
            </div>
          </div>

          {/* Address */}
          <div className="card p-6">
            <h2 className="font-semibold text-gray-800 mb-4">Address</h2>
            <div className="grid grid-cols-2 gap-4">
              <div className="col-span-2">
                <label className="block text-xs font-medium text-gray-600 mb-1">Street Address</label>
                <input value={form.address} onChange={set('address')} placeholder="123 Medical Street"
                  className={inputCls} />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">City</label>
                <input value={form.city} onChange={set('city')} placeholder="Mumbai" className={inputCls} />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">State</label>
                <input value={form.state} onChange={set('state')} placeholder="Maharashtra" className={inputCls} />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Pincode</label>
                <input value={form.pincode} onChange={set('pincode')} placeholder="400001" className={inputCls} />
              </div>
            </div>
          </div>

          {/* Subscription Plan */}
          <div className="card p-6">
            <h2 className="font-semibold text-gray-800 mb-4 flex items-center gap-2">
              <Calendar className="w-4 h-4 text-primary-500" /> Subscription Plan
            </h2>
            {form.plan === 'TRIAL' && (
              <p className="mb-3 text-sm text-amber-700 bg-amber-50 border border-amber-200 rounded-lg px-3 py-2">
                This center is on the old Trial plan, which is no longer offered. Choose a plan below to move it.
              </p>
            )}
            {PLANS.length === 0 && <p className="mb-3 text-sm text-gray-500">Loading plans…</p>}
            <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 mb-5">
              {PLANS.map(p => (
                <button key={p.value} type="button" onClick={() => handlePlanChange(p.value)}
                  className={`p-3 rounded-xl border-2 text-left transition-all ${
                    form.plan === p.value ? 'border-primary-500 bg-primary-50' : 'border-gray-200 hover:border-gray-300'
                  }`}>
                  <div className={`text-sm font-semibold mb-1 ${form.plan === p.value ? 'text-primary-700' : 'text-gray-700'}`}>
                    {p.label}
                    {form.plan === p.value && <CheckCircle className="w-3.5 h-3.5 inline ml-1 text-primary-600" />}
                  </div>
                  <div className="text-xs text-gray-500">{p.desc}</div>
                  {p.value !== 'CUSTOM' && (
                    <div className="text-xs text-gray-500">
                      {PLAN_CENTERS[p.value]} center{PLAN_CENTERS[p.value] === 1 ? '' : 's'} · {PLAN_RADIOLOGISTS[p.value]}
                    </div>
                  )}
                  {prices && p.value !== 'CUSTOM' && (
                    <div className="text-xs font-semibold text-gray-700 mt-1">
                      ₹{Number(prices[p.value] ?? 0).toLocaleString('en-IN')}/mo
                      <div className="font-normal text-gray-500">Extra study ₹{Number(prices[`EXTRA_${p.value}`] ?? 0).toLocaleString('en-IN')}</div>
                    </div>
                  )}
                </button>
              ))}
            </div>

            {/* Custom plan terms */}
            {isCustom && (
              <div className="mb-5 p-4 rounded-xl border-2 border-amber-200 bg-amber-50/50">
                <div className="text-sm font-semibold text-gray-800 mb-3">Custom plan terms</div>
                <div className="grid grid-cols-3 gap-3">
                  {([
                    { k: 'customPlanPrice', label: 'Plan price (₹/month)' },
                    { k: 'customExtraStudyPrice', label: 'Extra study (₹ each, 0 = stop at limit)' },
                    { k: 'customMaxCenters', label: 'Centers included' },
                    { k: 'customMaxRadiologists', label: 'Radiologists (0 = unlimited)' },
                  ] as const).map(({ k, label }) => (
                    <div key={k}>
                      <label className="block text-xs font-medium text-gray-600 mb-1">{label}</label>
                      <input type="number" min={0} value={form[k]}
                        onChange={e => setForm(f => ({ ...f, [k]: Math.max(0, Number(e.target.value) || 0) }))}
                        className={inputCls} />
                    </div>
                  ))}
                </div>
                <p className="text-xs text-gray-500 mt-2">Set the monthly study limit in "Max Studies / Month" below.</p>
              </div>
            )}

            {/* Reporting mode — workstation has a one-time installation charge only */}
            <div className="mb-5">
              <label className="block text-xs font-medium text-gray-600 mb-2">Reporting Mode</label>
              <div className="grid grid-cols-2 gap-3">
                {[
                  { on: true, title: 'Workstation', desc: 'DICOM viewer + report editor, linked to PACS', price: installPrice },
                  { on: false, title: 'Report editor only', desc: 'No viewer and no PACS sync', price: 0 },
                ].map(o => (
                  <button key={o.title} type="button"
                    onClick={() => setForm(f => ({ ...f, workstationEnabled: o.on }))}
                    className={`p-3 rounded-xl border-2 text-left transition-all ${
                      form.workstationEnabled === o.on ? 'border-primary-500 bg-primary-50' : 'border-gray-200 hover:border-gray-300'
                    }`}>
                    <div className={`text-sm font-semibold ${form.workstationEnabled === o.on ? 'text-primary-700' : 'text-gray-700'}`}>
                      {o.title}
                      {form.workstationEnabled === o.on && <CheckCircle className="w-3.5 h-3.5 inline ml-1 text-primary-600" />}
                    </div>
                    <div className="text-xs text-gray-500">{o.desc}</div>
                    <div className="text-xs font-semibold text-gray-700 mt-1">
                      {o.on ? `₹${o.price.toLocaleString('en-IN')} one-time installation · no monthly charge` : 'No extra charge'}
                    </div>
                  </button>
                ))}
              </div>
              <div className="mt-4 grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">
                    Extra centers (branches) · ₹{centerPrice.toLocaleString('en-IN')} one-time each
                  </label>
                  <input type="number" min={0} value={form.extraBranches}
                    onChange={e => setForm(f => ({ ...f, extraBranches: Math.max(0, Number(e.target.value) || 0) }))}
                    className={inputCls} />
                  <p className="text-xs text-gray-400 mt-1">
                    Plan includes {includedCenters} center{includedCenters === 1 ? '' : 's'}
                  </p>
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">
                    Extra radiologists · ₹{radPrice.toLocaleString('en-IN')}/mo each
                  </label>
                  <input type="number" min={0} value={form.extraRadiologists}
                    disabled={unlimitedRads}
                    onChange={e => setForm(f => ({ ...f, extraRadiologists: Math.max(0, Number(e.target.value) || 0) }))}
                    className={inputCls} />
                  <p className="text-xs text-gray-400 mt-1">
                    Plan includes {isCustom ? (form.customMaxRadiologists === 0 ? 'unlimited radiologists' : `${form.customMaxRadiologists} radiologists`) : PLAN_RADIOLOGISTS[form.plan]}
                  </p>
                </div>
              </div>
              <div className="mt-3">
                <label className="block text-xs font-medium text-gray-600 mb-1">Image storage</label>
                <select value={form.storageRetention}
                  onChange={e => setForm(f => ({ ...f, storageRetention: e.target.value as StorageRetention }))}
                  className={inputCls}>
                  {(RETENTION_OFFERED.includes(form.storageRetention) ? RETENTION_OFFERED : [...RETENTION_OFFERED, form.storageRetention]).map(r => (
                    <option key={r} value={r}>
                      {RETENTION_LABEL[r]}{r === 'DAYS_10' ? ' (free, included)' : ` · ₹${Number(prices?.[`STORAGE_${r}`] ?? 0).toLocaleString('en-IN')} per study`}
                    </option>
                  ))}
                </select>
                <p className="text-xs text-gray-400 mt-1">Charged on each study registered, on top of the monthly charge</p>
              </div>
              <div className="mt-3 flex items-center justify-between bg-gray-50 border border-gray-200 rounded-lg px-4 py-2.5 text-sm">
                <span className="text-gray-600">
                  Monthly charge: plan ₹{planPrice.toLocaleString('en-IN')}
                  {form.extraRadiologists > 0 && <> + {form.extraRadiologists} radiologist × ₹{radPrice.toLocaleString('en-IN')}</>}
                </span>
                <span className="font-bold text-gray-900">₹{monthlyTotal.toLocaleString('en-IN')}/mo</span>
              </div>
              {oneTimeTotal > 0 && (
                <div className="mt-2 flex items-center justify-between bg-primary-50 border border-primary-200 rounded-lg px-4 py-2 text-sm">
                  <span className="text-primary-800">
                    One-time:
                    {form.workstationEnabled && <> workstation installation ₹{installPrice.toLocaleString('en-IN')}</>}
                    {form.workstationEnabled && form.extraBranches > 0 && ' +'}
                    {form.extraBranches > 0 && <> {form.extraBranches} extra center × ₹{centerPrice.toLocaleString('en-IN')}</>}
                  </span>
                  <span className="font-bold text-primary-900">₹{oneTimeTotal.toLocaleString('en-IN')}</span>
                </div>
              )}
              {prices && Object.values(prices).every(v => Number(v) === 0) && (
                <p className="text-xs text-amber-600 mt-1">Prices are not set yet. Set them on the Pricing page.</p>
              )}
            </div>
            <div className="grid grid-cols-2 gap-4">
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Subscription Status</label>
                <select value={form.subscriptionStatus}
                  onChange={e => setForm(f => ({ ...f, subscriptionStatus: e.target.value as SubscriptionStatus }))}
                  className={inputCls}>
                  {(form.subscriptionStatus === 'TRIAL' ? ['TRIAL' as SubscriptionStatus, ...SUB_STATUSES] : SUB_STATUSES)
                    .map(s => <option key={s} value={s}>{s}</option>)}
                </select>
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Max Studies / Month</label>
                <input type="number" value={form.maxStudiesPerMonth}
                  onChange={e => setForm(f => ({ ...f, maxStudiesPerMonth: Number(e.target.value) }))}
                  className={inputCls} />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Plan Start Date</label>
                <input id="f-planStartDate" type="date" value={form.planStartDate} onChange={set('planStartDate')} className={cls('planStartDate')} />
                <FieldErr k="planStartDate" />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Plan End Date</label>
                <input id="f-planEndDate" type="date" value={form.planEndDate} onChange={set('planEndDate')} className={cls('planEndDate')} />
                <FieldErr k="planEndDate" />
              </div>
            </div>
          </div>

          {/* Admin Account — only shown when creating */}
          {!isEdit && (
            <div className="card p-6 border-2 border-primary-100">
              <h2 className="font-semibold text-gray-800 mb-1 flex items-center gap-2">
                <KeyRound className="w-4 h-4 text-primary-500" /> Initial Admin Account
              </h2>
              <p className="text-xs text-gray-500 mb-4">
                The centre's first login. They sign in with this email or mobile; the username is made for them as admin@&lt;centre code&gt;.
              </p>
              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Mobile *</label>
                  <input id="f-adminMobile" value={adminForm.adminMobile} onChange={setAdmin('adminMobile')} inputMode="tel"
                    placeholder="98765 43210" className={cls('adminMobile')} />
                  <FieldErr k="adminMobile" />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Full Name</label>
                  <input value={adminForm.adminFullName} onChange={setAdmin('adminFullName')}
                    placeholder="e.g. ABC Admin" className={inputCls} />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Email *</label>
                  <input id="f-adminEmail" value={adminForm.adminEmail} onChange={setAdmin('adminEmail')}
                    type="email" placeholder="admin@abcdiag.com" className={cls('adminEmail')} />
                  <FieldErr k="adminEmail" />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">
                    Password <span className="text-gray-400 font-normal">(auto-generated if blank)</span>
                  </label>
                  <div className="flex gap-2">
                    <div className="relative flex-1">
                      <input id="f-adminPassword" value={adminForm.adminPassword} onChange={setAdmin('adminPassword')}
                        type={showAdminPass ? 'text' : 'password'}
                        placeholder="Leave blank to auto-generate"
                        className={`${inputCls} pr-10`} />
                      <button type="button" onClick={() => setShowAdminPass(v => !v)}
                        className="absolute right-3 top-1/2 -translate-y-1/2 text-gray-400 hover:text-gray-600">
                        {showAdminPass ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                      </button>
                    </div>
                    <button
                      type="button"
                      onClick={() => {
                        const pwd = generatePassword()
                        setAdminForm(f => ({ ...f, adminPassword: pwd }))
                        setShowAdminPass(true)
                        navigator.clipboard.writeText(pwd).then(() =>
                          toast.success('Password generated & copied to clipboard')
                        ).catch(() =>
                          toast.success('Password generated')
                        )
                      }}
                      className="shrink-0 flex items-center gap-1.5 px-3 py-2 text-xs font-medium rounded-lg border border-primary-200 bg-primary-50 text-primary-700 hover:bg-primary-100 transition-colors"
                      title="Generate a secure random password"
                    >
                      <RefreshCw className="w-3.5 h-3.5" />
                      Generate
                    </button>
                  </div>
                  <FieldErr k="adminPassword" />
                </div>
              </div>
              {adminForm.adminEmail && (
                <p className="mt-3 text-xs text-primary-700 bg-primary-50 rounded-lg px-3 py-2">
                  A <strong>Center Admin</strong> account will be created for <strong>{adminForm.adminEmail}</strong>.
                  The credentials will be shown after the center is created.
                </p>
              )}
              <div className="mt-4 space-y-2 border-t border-gray-100 pt-4">
                <label className="flex items-start gap-2 text-sm text-gray-700">
                  <input type="checkbox" className="mt-0.5" checked={sendWelcome} onChange={e => setSendWelcome(e.target.checked)} />
                  <span>Email a welcome note, the plan details and the first invoice from <strong>hello@labnexa.in</strong> to the admin and centre email</span>
                </label>
                {sendWelcome && (
                  <label className="flex items-start gap-2 text-sm text-gray-700 pl-6">
                    <input type="checkbox" className="mt-0.5" checked={emailPassword} onChange={e => setEmailPassword(e.target.checked)} />
                    <span>Include the temporary password in that email</span>
                  </label>
                )}
              </div>
            </div>
          )}

          {/* Notes */}
          <div className="card p-6">
            <h2 className="font-semibold text-gray-800 mb-4">Internal Notes</h2>
            <textarea value={form.notes} onChange={set('notes')} rows={3}
              placeholder="Notes about this center (internal only)..."
              className={`${inputCls} resize-none`} />
          </div>
        </div>

        {/* Right: logo + stats */}
        <div className="space-y-6">
          {/* Logo */}
          <div className="card p-6">
            <h2 className="font-semibold text-gray-800 mb-4">Center Logo</h2>
            <div className="flex flex-col items-center">
              <div onClick={() => fileRef.current?.click()}
                className="w-32 h-32 rounded-2xl border-2 border-dashed border-gray-200 flex items-center justify-center cursor-pointer hover:border-primary-400 hover:bg-primary-50 transition-colors overflow-hidden mb-3">
                {logoPreview
                  ? <img src={logoPreview} alt="logo" className="w-full h-full object-cover" />
                  : <div className="text-center text-gray-400">
                      <Upload className="w-8 h-8 mx-auto mb-1" />
                      <p className="text-xs">Upload logo</p>
                    </div>
                }
              </div>
              <input ref={fileRef} type="file" accept="image/*" onChange={handleLogoChange} className="hidden" />
              <div className="flex gap-2">
                <button type="button" onClick={() => fileRef.current?.click()}
                  className="btn-secondary text-xs py-1 px-3">
                  <Upload className="w-3 h-3" /> Browse
                </button>
                {logoPreview && (
                  <button type="button" onClick={() => { setLogoPreview(null); setLogoFile(null) }}
                    className="text-xs py-1 px-3 rounded-lg border border-red-200 text-red-500 hover:bg-red-50">
                    <X className="w-3 h-3" />
                  </button>
                )}
              </div>
              <p className="text-xs text-gray-400 mt-2">PNG, JPG up to 5MB</p>
            </div>
          </div>

          {/* Stats (edit only) */}
          {isEdit && center && (
            <div className="card p-6">
              <h2 className="font-semibold text-gray-800 mb-4">Center Stats</h2>
              <div className="space-y-3">
                {[
                  { label: 'Total Patients',     value: center.totalPatients,  icon: Users,      color: 'text-primary-500' },
                  { label: 'Total Studies',      value: center.totalStudies,   icon: TrendingUp, color: 'text-primary-500' },
                  { label: 'Total Users',        value: center.totalUsers,     icon: Users,      color: 'text-green-500' },
                  { label: 'This Month Studies', value: center.monthlyStudies, icon: Activity,   color: 'text-amber-500' },
                ].map(({ label, value, icon: Icon, color }) => (
                  <div key={label} className="flex items-center justify-between py-2 border-b border-gray-50 last:border-0">
                    <div className="flex items-center gap-2 text-sm text-gray-600">
                      <Icon className={`w-4 h-4 ${color}`} />
                      {label}
                    </div>
                    <span className="font-bold text-gray-800">{value.toLocaleString()}</span>
                  </div>
                ))}
              </div>
              <div className="mt-3 pt-3 border-t border-gray-100 text-xs text-gray-400">
                Created {fmtDateTime(center.createdAt)}
              </div>
            </div>
          )}

          {isEdit && center && (
            <div className="card p-6">
              <h2 className="font-semibold text-gray-800 mb-3">Quick Info</h2>
              <div className="space-y-2 text-sm">
                <div className="flex justify-between">
                  <span className="text-gray-500">Status</span>
                  <span className={`font-medium ${center.isActive ? 'text-green-600' : 'text-red-500'}`}>
                    {center.isActive ? 'Active' : 'Inactive'}
                  </span>
                </div>
                <div className="flex justify-between">
                  <span className="text-gray-500">Monthly usage</span>
                  <span className="font-medium text-gray-800">
                    {center.monthlyStudies} / {center.maxStudiesPerMonth}
                  </span>
                </div>
                {(center.extraStudiesThisMonth ?? 0) > 0 && (
                <div className="flex justify-between text-sm">
                  <span className="text-amber-600">Extra studies this month</span>
                  <span className="font-medium text-amber-700">
                    {center.extraStudiesThisMonth} · ₹{Number(center.extraChargesThisMonth ?? 0).toLocaleString('en-IN')}
                  </span>
                </div>
                )}
                {center.planEndDate && (
                  <div className="flex justify-between">
                    <span className="text-gray-500">Expires</span>
                    <span className="font-medium text-gray-800">{fmtDateTime(center.planEndDate)}</span>
                  </div>
                )}
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  )
}
