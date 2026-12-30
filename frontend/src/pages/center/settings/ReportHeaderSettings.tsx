import { useEffect, useRef, useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Loader2, Upload, Trash2 } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../../services/api'
import { useAuthStore } from '../../../store/authStore'
import { ReportHeader, useReportHeader } from '../../../components/common/Letterhead'
import TemplatePreview from '../../../components/common/TemplatePreview'
import type { Branch } from '../../../types'

const SAMPLE = {
  templateName: 'CT Chest',
  studyDescription: 'CT Chest Plain',
  modality: 'CT',
  findingsTemplate: 'Lungs are clear. No pleural effusion.\nMediastinal structures are normal in size.',
  impressionTemplate: 'No acute abnormality.',
}

function errMsg(e: unknown, fallback: string) {
  return (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? fallback
}

/** Set how reports (and bills) of a branch are headed. Branch managers edit their own branch. */
export default function ReportHeaderSettings() {
  const qc = useQueryClient()
  const me = useAuthStore(s => s.user)
  const isCenterAdmin = me?.role === 'CENTER_ADMIN'
  const fileRef = useRef<HTMLInputElement>(null)

  const { data: branches = [] } = useQuery<Branch[]>({
    queryKey: ['branches'],
    queryFn: () => api.get('/branches').then(r => r.data),
    enabled: isCenterAdmin,
  })
  const [branchId, setBranchId] = useState<number | null>(isCenterAdmin ? null : me?.branchId ?? null)
  const { data: saved, isLoading } = useReportHeader(branchId)
  const [form, setForm] = useState<ReportHeader | null>(null)
  useEffect(() => { if (saved) setForm(saved) }, [saved])

  const refresh = (h: ReportHeader) => {
    qc.setQueryData(['report-header', branchId ?? 'main'], h)
    qc.invalidateQueries({ queryKey: ['report-header'] })
    setForm(h)
  }

  const saveMut = useMutation({
    mutationFn: () => api.put(`/branches/${form!.branchId}/header`, form).then(r => r.data as ReportHeader),
    onSuccess: (h) => { refresh(h); toast.success('Report header saved') },
    onError: (e) => toast.error(errMsg(e, 'Could not save the header')),
  })
  const logoMut = useMutation({
    mutationFn: (file: File) => {
      const fd = new FormData(); fd.append('file', file)
      return api.post(`/branches/${form!.branchId}/logo`, fd, { headers: { 'Content-Type': 'multipart/form-data' } })
        .then(r => r.data as ReportHeader)
    },
    onSuccess: (h) => { refresh({ ...form!, logoUrl: h.logoUrl }); toast.success('Logo uploaded') },
    onError: (e) => toast.error(errMsg(e, 'Could not upload the logo')),
  })
  const removeLogoMut = useMutation({
    mutationFn: () => api.delete(`/branches/${form!.branchId}/logo`).then(r => r.data as ReportHeader),
    onSuccess: (h) => { refresh({ ...form!, logoUrl: h.logoUrl }); toast.success('Logo removed') },
    onError: (e) => toast.error(errMsg(e, 'Could not remove the logo')),
  })

  if (isLoading || !form) return <div className="flex items-center justify-center h-64 text-gray-400">Loading…</div>

  const set = <K extends keyof ReportHeader>(k: K, v: ReportHeader[K]) => setForm(f => f ? { ...f, [k]: v } : f)
  const text = (k: keyof ReportHeader, label: string, opts: { placeholder?: string; max?: number; area?: boolean } = {}) => (
    <label className="block">
      <span className="label">{label}</span>
      {opts.area ? (
        <textarea rows={2} maxLength={opts.max} value={(form[k] as string) ?? ''} placeholder={opts.placeholder}
          onChange={e => set(k, e.target.value as never)} className="input resize-none" />
      ) : (
        <input maxLength={opts.max} value={(form[k] as string) ?? ''} placeholder={opts.placeholder}
          onChange={e => set(k, e.target.value as never)} className="input" />
      )}
    </label>
  )
  const preprinted = form.letterheadMode === 'PREPRINTED'

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-title">Report Header</h1>
          <p className="text-sm text-gray-500 mt-1">
            How reports and bills of {isCenterAdmin ? 'each branch' : 'your branch'} look at the top and bottom.
          </p>
        </div>
        {isCenterAdmin && branches.length > 1 && (
          <select value={form.branchId} onChange={e => { setForm(null); setBranchId(Number(e.target.value)) }} className="input w-56">
            {branches.map(b => <option key={b.id} value={b.id}>{b.name}{b.main ? ' (main)' : ''}</option>)}
          </select>
        )}
      </div>

      <div className="grid xl:grid-cols-[minmax(0,1fr)_minmax(0,1.1fr)] gap-6 items-start">
        {/* Form */}
        <div className="space-y-6">
          <section className="card p-6 space-y-4">
            <h2 className="text-base font-semibold text-gray-900">Paper</h2>
            <div className="grid sm:grid-cols-2 gap-3">
              {([
                ['SYSTEM', 'Print our header', 'Logo, name and contact details are printed on plain paper.'],
                ['PREPRINTED', 'Pre-printed letterhead', 'Your paper already has a header. We leave that space blank.'],
              ] as const).map(([v, t, d]) => (
                <button key={v} type="button" onClick={() => set('letterheadMode', v)}
                  className={`text-left rounded-lg border-2 p-3 ${form.letterheadMode === v ? 'border-primary-600 bg-primary-50' : 'border-gray-200 hover:border-primary-300'}`}>
                  <div className="text-sm font-semibold text-gray-900">{t}</div>
                  <div className="text-xs text-gray-500 mt-0.5">{d}</div>
                </button>
              ))}
            </div>
            {preprinted && (
              <div className="grid sm:grid-cols-2 gap-3">
                <label className="block">
                  <span className="label">Space at the top (mm)</span>
                  <input type="number" min={10} max={120} value={form.headerSpaceMm}
                    onChange={e => set('headerSpaceMm', Math.min(120, Math.max(10, Number(e.target.value) || 10)))} className="input" />
                </label>
                <label className="block">
                  <span className="label">Space at the bottom (mm)</span>
                  <input type="number" min={0} max={80} value={form.footerSpaceMm}
                    onChange={e => set('footerSpaceMm', Math.min(80, Math.max(0, Number(e.target.value) || 0)))} className="input" />
                </label>
                <p className="sm:col-span-2 text-xs text-gray-500">Measure your letterhead with a ruler. Bills still print the full header.</p>
              </div>
            )}
          </section>

          <section className={`card p-6 space-y-4 ${preprinted ? 'opacity-60' : ''}`}>
            <div className="flex items-center justify-between">
              <h2 className="text-base font-semibold text-gray-900">Header</h2>
              {preprinted && <span className="text-xs text-gray-500">Used on bills only</span>}
            </div>

            <div className="flex items-center gap-4">
              <div className="w-24 h-16 rounded-lg border border-dashed border-gray-300 flex items-center justify-center bg-gray-50 overflow-hidden">
                {form.logoUrl ? <img src={form.logoUrl} alt="Logo" className="max-h-14 max-w-[88px] object-contain" />
                  : <span className="text-xs text-gray-400">No logo</span>}
              </div>
              <div className="flex flex-wrap gap-2">
                <input ref={fileRef} type="file" accept="image/png,image/jpeg" className="hidden"
                  onChange={e => { const f = e.target.files?.[0]; if (f) logoMut.mutate(f); e.target.value = '' }} />
                <button type="button" onClick={() => fileRef.current?.click()} disabled={logoMut.isPending} className="btn-secondary">
                  {logoMut.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <Upload className="w-4 h-4" />}
                  {form.logoUrl ? 'Change logo' : 'Upload logo'}
                </button>
                {form.logoUrl && (
                  <button type="button" onClick={() => removeLogoMut.mutate()} disabled={removeLogoMut.isPending}
                    className="btn-secondary text-red-600"><Trash2 className="w-4 h-4" /> Remove</button>
                )}
                <p className="w-full text-xs text-gray-500">PNG or JPG, under 500 KB. A wide logo with a clear background prints best.</p>
              </div>
            </div>

            {text('title', 'Name on the report', { placeholder: form.centerName, max: 150 })}
            {text('tagline', 'Line under the name', { placeholder: 'e.g. Advanced Imaging & Diagnostics', max: 200 })}
            {text('address', 'Address', { max: 255, area: true })}
            <div className="grid sm:grid-cols-2 gap-3">
              {text('phone', 'Phone', { max: 40 })}
              {text('email', 'Email', { max: 150 })}
            </div>
            {text('website', 'Website', { placeholder: 'www.example.com', max: 150 })}
            {text('registration', 'Registration / licence line', { placeholder: 'e.g. Reg. No. MP/1234 | AERB licensed', max: 250 })}
          </section>

          <section className="card p-6 space-y-4">
            <h2 className="text-base font-semibold text-gray-900">Footer</h2>
            {text('footer', 'Note at the bottom of every report', {
              placeholder: 'e.g. This report is not valid for medico-legal purposes. Please correlate clinically.', max: 600, area: true })}
          </section>

          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => saved && setForm(saved)} className="btn-secondary">Undo changes</button>
            <button type="button" onClick={() => saveMut.mutate()} disabled={saveMut.isPending} className="btn-primary">
              {saveMut.isPending && <Loader2 className="w-4 h-4 animate-spin" />} Save header
            </button>
          </div>
        </div>

        {/* Live preview */}
        <div className="xl:sticky xl:top-4">
          <h2 className="text-sm font-semibold text-gray-700 mb-2">Preview</h2>
          <TemplatePreview data={SAMPLE} header={form} />
        </div>
      </div>
    </div>
  )
}
