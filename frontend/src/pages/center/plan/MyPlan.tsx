import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { CheckCircle, Clock, Loader2, X, Send } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../../services/api'
import type { CenterPlan, PlanInfo, PlanRequest, StorageRetention } from '../../../types'
import { RETENTION_LABEL } from '../../../types'
import { fmtDateTime } from '../../../utils/date'
import type { PlanInvoice } from '../../../types'
import { InvoiceStatus, downloadInvoice, fmtDate } from '../../../components/common/InvoiceBits'
import { Download } from 'lucide-react'
import PaySection from './PaySection'

const planLabelMap: Record<string, string> = {
  TRIAL: 'Trial', STARTER: 'Starter', PROFESSIONAL: 'Professional', ENTERPRISE: 'Enterprise', CUSTOM: 'Custom',
}

const inr = (v: number | null | undefined) => {
  const n = Number(v ?? 0)
  return `₹${n.toLocaleString('en-IN', Number.isInteger(n) ? {} : { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

const statusStyle: Record<PlanRequest['status'], string> = {
  PENDING: 'bg-amber-100 text-amber-700',
  APPROVED: 'bg-green-100 text-green-700',
  REJECTED: 'bg-red-100 text-red-700',
  CANCELLED: 'bg-gray-100 text-gray-600',
}

function errMsg(e: unknown, fallback: string) {
  return (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? fallback
}

export default function MyPlan() {
  const qc = useQueryClient()
  const [selected, setSelected] = useState<CenterPlan | null>(null)
  const [note, setNote] = useState('')
  const [wantWorkstation, setWantWorkstation] = useState<boolean | null>(null)
  const [wantCenters, setWantCenters] = useState<number | null>(null)
  const [wantRads, setWantRads] = useState<number | null>(null)
  const [wantRetention, setWantRetention] = useState<StorageRetention | null>(null)

  const { data, isLoading } = useQuery<PlanInfo>({
    queryKey: ['my-plan'],
    queryFn: () => api.get('/centers/my/plan').then(r => r.data),
  })
  const { data: invoices = [] } = useQuery<PlanInvoice[]>({
    queryKey: ['my-invoices'],
    queryFn: () => api.get('/centers/my/invoices').then(r => r.data),
  })

  const requestMut = useMutation({
    mutationFn: () => api.post('/centers/my/plan/requests', {
      requestedPlan: selected, requestedWorkstation: wantWorkstation,
      requestedExtraBranches: wantCenters, requestedExtraRadiologists: wantRads,
      requestedRetention: wantRetention, note: note || null,
    }),
    onSuccess: () => {
      toast.success('Request sent. We will confirm your plan change shortly.')
      setSelected(null); setNote(''); setWantWorkstation(null); setWantCenters(null); setWantRads(null); setWantRetention(null)
      qc.invalidateQueries({ queryKey: ['my-plan'] })
    },
    onError: (e) => toast.error(errMsg(e, 'Could not send the request')),
  })

  const cancelMut = useMutation({
    mutationFn: (id: number) => api.delete(`/centers/my/plan/requests/${id}`),
    onSuccess: () => {
      toast.success('Request cancelled')
      qc.invalidateQueries({ queryKey: ['my-plan'] })
    },
    onError: (e) => toast.error(errMsg(e, 'Could not cancel the request')),
  })

  if (isLoading || !data) {
    return <div className="flex items-center justify-center h-64 text-gray-400">Loading plan…</div>
  }

  const expired = data.access === 'EXPIRED'
  const usagePct = data.maxStudiesPerMonth > 0
    ? Math.min(100, Math.round((data.studiesThisMonth / data.maxStudiesPerMonth) * 100)) : 0
  const paidPlans = data.plans.filter(p => p.plan !== 'TRIAL')
  const ws = wantWorkstation ?? data.workstationEnabled
  const selectedOption = data.plans.find(p => p.plan === selected)
  const centers = wantCenters ?? data.extraBranches
  const rads = wantRads ?? data.extraRadiologists
  const unlimitedRads = selectedOption?.maxRadiologists === 0
  const selectedPrice = selected
    ? Number(selectedOption?.monthlyPrice ?? 0)
      + (unlimitedRads ? 0 : Number(data.extraRadiologistPrice) * rads)
    : 0

  const suspended = data.access === 'BLOCKED'
  const remaining = data.maxStudiesPerMonth > 0 ? Math.max(0, data.maxStudiesPerMonth - data.studiesThisMonth) : null
  const statusText = suspended ? 'Suspended' : expired ? 'Expired' : data.subscriptionStatus === 'TRIAL' ? 'Trial' : 'Active'
  const statusCls = suspended || expired ? 'bg-red-100 text-red-700' : 'bg-green-100 text-green-700'
  const date = (d: string | null) => d ? new Date(d).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' }) : '—'
  const unlimited = data.maxRadiologists === 0
  const extraCenterOneTime = Number(data.oneTimeExtraCenters ?? 0)
  const wsOneTime = Number(data.oneTimeWorkstation ?? 0)

  const included: { label: string; value: React.ReactNode; note?: React.ReactNode }[] = [
    {
      label: 'Studies per month',
      value: data.maxStudiesPerMonth > 0 ? data.maxStudiesPerMonth.toLocaleString('en-IN') : 'No limit',
      note: Number(data.extraStudyPrice) > 0
        ? <>Above the limit: {inr(data.extraStudyPrice)} per extra study</>
        : 'New studies stop when the limit is reached',
    },
    {
      label: 'Centers / branches',
      value: <>{data.branchesAllowed} <span className="text-gray-500 font-normal">({data.branchesUsed} in use)</span></>,
      note: data.extraBranches > 0
        ? <>{data.planBranches} in plan + {data.extraBranches} extra</>
        : <>{data.planBranches} in plan · extra center {inr(data.extraCenterPrice)} one-time</>,
    },
    {
      label: 'Radiologists',
      value: unlimited
        ? <>Unlimited <span className="text-gray-500 font-normal">({data.radiologistsUsed} active)</span></>
        : <>{data.maxRadiologists} <span className="text-gray-500 font-normal">({data.radiologistsUsed} active)</span></>,
      note: unlimited ? 'No extra charge for more radiologists'
        : data.extraRadiologists > 0
          ? <>{data.planRadiologists} in plan + {data.extraRadiologists} extra at {inr(data.extraRadiologistPrice)}/month each</>
          : <>{data.planRadiologists} in plan · extra radiologist {inr(data.extraRadiologistPrice)}/month</>,
    },
    {
      label: 'Reporting mode',
      value: data.workstationEnabled ? 'Workstation' : 'Report editor only',
      note: data.workstationEnabled
        ? 'DICOM viewer next to the report · no monthly charge'
        : <>Add the DICOM viewer for {inr(data.workstationInstallationPrice)} one-time</>,
    },
    {
      label: 'Image storage',
      value: data.storageRetentionLabel,
      note: Number(data.storagePricePerStudy) > 0 ? <>{inr(data.storagePricePerStudy)} per study</> : 'Free with every plan (10 days)',
    },
    {
      label: 'Plan price',
      value: data.plan === 'CUSTOM' && Number(data.planMonthlyPrice) === 0 ? 'As agreed' : <>{inr(data.planMonthlyPrice)}<span className="text-gray-500 font-normal">/month</span></>,
      note: data.planDescription ?? undefined,
    },
  ]

  const charges: { label: string; detail?: string; amount: number }[] = [
    { label: `${data.planLabel} plan`, amount: Number(data.planMonthlyPrice) },
    ...(Number(data.extraRadiologistsMonthly) > 0 ? [{
      label: 'Extra radiologists', detail: `${data.extraRadiologists} × ${inr(data.extraRadiologistPrice)}`,
      amount: Number(data.extraRadiologistsMonthly),
    }] : []),
    ...(Number(data.storagePricePerStudy) > 0 ? [{
      label: `Image storage (${data.storageRetentionLabel})`, detail: `${data.studiesThisMonth} studies × ${inr(data.storagePricePerStudy)}`,
      amount: Number(data.storageChargesThisMonth),
    }] : []),
    ...(data.extraStudiesThisMonth > 0 ? [{
      label: 'Extra studies', detail: `${data.extraStudiesThisMonth} × ${inr(data.extraStudyPrice)}`,
      amount: Number(data.extraChargesThisMonth),
    }] : []),
  ]

  return (
    <div className="max-w-4xl space-y-6">
      <div>
        <h1 className="page-title">My Plan</h1>
        <p className="text-sm text-gray-500 mt-1">{data.centerName}</p>
      </div>

      <PaySection />

      {/* Plan and validity */}
      <section className="card p-6">
        <div className="flex flex-wrap items-start justify-between gap-6">
          <div>
            <div className="flex items-center gap-3">
              <h2 className="text-[28px] leading-none font-semibold text-gray-900">{data.planLabel}</h2>
              <span className={`text-xs font-semibold px-2.5 py-1 rounded-full ${statusCls}`}>{statusText}</span>
            </div>
            <p className="mt-3 text-sm text-gray-600">
              <span className="font-semibold text-gray-900 text-base">{inr(data.currentMonthlyPrice)}</span> per month
              {Number(data.extraRadiologistsMonthly) > 0 && <> (plan {inr(data.planMonthlyPrice)} + extra radiologists {inr(data.extraRadiologistsMonthly)})</>}
            </p>
            {Number(data.storagePricePerStudy) > 0 && (
              <p className="text-xs text-gray-500 mt-1">Image storage is charged per study on top of this.</p>
            )}
          </div>
          <dl className="grid grid-cols-3 gap-6 text-sm">
            <div><dt className="text-gray-500">Started</dt><dd className="mt-1 font-medium text-gray-900">{date(data.planStartDate)}</dd></div>
            <div><dt className="text-gray-500">Valid till</dt><dd className="mt-1 font-medium text-gray-900">{date(data.planEndDate)}</dd></div>
            <div>
              <dt className="text-gray-500">Days left</dt>
              <dd className={`mt-1 font-semibold ${expired ? 'text-red-600' : data.daysLeft !== null && data.daysLeft <= 7 ? 'text-amber-600' : 'text-gray-900'}`}>
                {data.daysLeft === null ? '—' : expired ? 'Expired' : data.daysLeft <= 0 ? 'Ends today' : data.daysLeft}
              </dd>
            </div>
          </dl>
        </div>
        {(expired || suspended) && (
          <p className="mt-5 text-sm bg-red-50 text-red-800 border border-red-200 rounded-lg px-4 py-3">
            {suspended
              ? 'Your account is suspended, so new work cannot be added. Contact the LabNexa team.'
              : 'Your plan has ended, so new patients and studies cannot be added. Renew below to continue.'}
          </p>
        )}
      </section>

      {/* What is included */}
      <section className="card">
        <h2 className="px-6 pt-5 pb-3 text-base font-semibold text-gray-900">What your plan includes</h2>
        <dl className="grid sm:grid-cols-2 lg:grid-cols-3 gap-px bg-gray-200 border-t border-gray-200 rounded-b-xl overflow-hidden">
          {included.map(row => (
            <div key={row.label} className="bg-white px-6 py-4">
              <dt className="text-sm text-gray-500">{row.label}</dt>
              <dd className="mt-1 text-[17px] font-semibold text-gray-900">{row.value}</dd>
              {row.note && <dd className="mt-1 text-xs text-gray-500 leading-relaxed">{row.note}</dd>}
            </div>
          ))}
        </dl>
      </section>

      {/* Usage */}
      <section className="card p-6">
        <div className="flex flex-wrap items-end justify-between gap-2">
          <h2 className="text-base font-semibold text-gray-900">Studies this month</h2>
          <span className="text-sm text-gray-600">
            <span className="font-display text-2xl font-semibold text-gray-900">{data.studiesThisMonth.toLocaleString('en-IN')}</span>
            {data.maxStudiesPerMonth > 0 && <> of {data.maxStudiesPerMonth.toLocaleString('en-IN')}</>}
          </span>
        </div>
        {data.maxStudiesPerMonth > 0 && (
          <div className="mt-3 h-2 bg-gray-100 rounded-full overflow-hidden">
            <div className={`h-full rounded-full ${usagePct >= 100 ? 'bg-red-500' : usagePct >= 90 ? 'bg-amber-500' : 'bg-primary-500'}`}
              style={{ width: `${usagePct}%` }} />
          </div>
        )}
        <p className="text-sm text-gray-600 mt-3">
          {remaining === null ? 'Your plan has no monthly study limit.'
            : remaining > 0 ? `${remaining.toLocaleString('en-IN')} studies left this month.`
            : Number(data.extraStudyPrice) > 0
              ? `Limit reached. ${data.extraStudiesThisMonth} extra ${data.extraStudiesThisMonth === 1 ? 'study' : 'studies'} so far at ${inr(data.extraStudyPrice)} each.`
              : 'Limit reached. New studies can be added again next month, or after an upgrade.'}
        </p>
        <p className="text-xs text-gray-400 mt-1">The count is for the whole account, all branches together, and resets on the 1st of every month.</p>
      </section>

      {/* Charges */}
      <section className="card">
        <h2 className="px-6 pt-5 pb-3 text-base font-semibold text-gray-900">Charges for this month so far</h2>
        <table className="w-full text-sm border-t border-gray-200">
          <tbody className="divide-y divide-gray-100">
            {charges.map(c => (
              <tr key={c.label}>
                <td className="px-6 py-3 text-gray-900">{c.label}{c.detail && <span className="block text-xs text-gray-500">{c.detail}</span>}</td>
                <td className="px-6 py-3 text-right tabular-nums text-gray-900">{inr(c.amount)}</td>
              </tr>
            ))}
            <tr className="bg-gray-50">
              <td className="px-6 py-3 font-semibold text-gray-900">Estimated total</td>
              <td className="px-6 py-3 text-right font-semibold tabular-nums text-gray-900">{inr(data.estimatedThisMonth)}</td>
            </tr>
          </tbody>
        </table>
        {(wsOneTime > 0 || extraCenterOneTime > 0) && (
          <div className="px-6 py-4 border-t border-gray-200 text-sm">
            <div className="text-gray-500 mb-2">One-time charges for your set-up (not monthly)</div>
            <ul className="space-y-1">
              {wsOneTime > 0 && <li className="flex justify-between"><span>Workstation installation</span><span className="tabular-nums">{inr(wsOneTime)}</span></li>}
              {extraCenterOneTime > 0 && <li className="flex justify-between"><span>Extra centers ({data.extraBranches} × {inr(data.extraCenterPrice)})</span><span className="tabular-nums">{inr(extraCenterOneTime)}</span></li>}
            </ul>
          </div>
        )}
        <p className="px-6 pb-5 pt-1 text-xs text-gray-400">Estimate based on this month's usage. Taxes, if any, are added on the invoice.</p>
      </section>

      {/* Invoices */}
      <section className="card">
        <div className="px-6 pt-5 pb-3 flex items-center justify-between">
          <h2 className="text-base font-semibold text-gray-900">Invoices</h2>
          <span className="text-xs text-gray-500">Questions: <a href="mailto:hello@labnexa.in" className="text-primary-700 hover:underline">hello@labnexa.in</a></span>
        </div>
        {invoices.length === 0 ? (
          <p className="px-6 pb-5 text-sm text-gray-500">No invoices yet.</p>
        ) : (
          <table className="w-full text-sm border-t border-gray-200">
            <thead>
              <tr className="text-left text-xs text-gray-500 bg-gray-50">
                <th className="px-6 py-2 font-medium">Invoice</th>
                <th className="px-3 py-2 font-medium">Date</th>
                <th className="px-3 py-2 font-medium">For</th>
                <th className="px-3 py-2 font-medium text-right">Amount</th>
                <th className="px-3 py-2 font-medium">Status</th>
                <th className="px-6 py-2" />
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-100">
              {invoices.map(i => (
                <tr key={i.id}>
                  <td className="px-6 py-3 font-medium text-gray-900">{i.invoiceNo}</td>
                  <td className="px-3 py-3 text-gray-600">{fmtDate(i.issueDate)}</td>
                  <td className="px-3 py-3 text-gray-600">
                    {i.planLabel} plan{i.periodStart && i.periodEnd ? `, ${fmtDate(i.periodStart)} to ${fmtDate(i.periodEnd)}` : ''}
                  </td>
                  <td className="px-3 py-3 text-right tabular-nums text-gray-900">{inr(i.total)}</td>
                  <td className="px-3 py-3">
                    <InvoiceStatus status={i.status} overdue={i.overdue} claim={i.claimStatus} />
                    {i.status === 'PAID' && i.paidOn && <div className="text-xs text-gray-400 mt-1">Paid {fmtDate(i.paidOn)}</div>}
                  </td>
                  <td className="px-6 py-3 text-right">
                    <button onClick={() => downloadInvoice(`/centers/my/invoices/${i.id}/pdf`, i.invoiceNo)}
                      className="inline-flex items-center gap-1 text-primary-700 hover:text-primary-900 text-sm font-medium">
                      <Download className="w-4 h-4" /> PDF
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>

      {/* Pending request */}
      {data.pendingRequest && (
        <div className="bg-amber-50 border border-amber-200 rounded-xl p-5 flex items-start gap-3">
          <Clock className="w-5 h-5 text-amber-600 flex-shrink-0 mt-0.5" />
          <div className="flex-1 text-sm text-amber-900">
            <div className="font-semibold">
              Request to move to {data.pendingRequest.requestedPlanLabel ?? planLabelMap[data.pendingRequest.requestedPlan] ?? data.pendingRequest.requestedPlan} is pending
            </div>
            <div className="mt-0.5">Sent {fmtDateTime(data.pendingRequest.createdAt)}. Your plan changes once it is approved.</div>
          </div>
          <button onClick={() => cancelMut.mutate(data.pendingRequest!.id)} disabled={cancelMut.isPending}
            className="text-sm text-amber-800 hover:text-amber-950 flex items-center gap-1">
            <X className="w-4 h-4" /> Cancel
          </button>
        </div>
      )}

      {/* Plans */}
      <div>
        <h2 className="text-base font-semibold text-gray-900 mb-3">
          {expired ? 'Renew or upgrade your plan' : 'Change plan'}
        </h2>
        <div className="grid sm:grid-cols-3 gap-4">
          {paidPlans.map(p => {
            const isCurrent = p.plan === data.plan
            const disabled = !!data.pendingRequest
            const isSelected = selected === p.plan
            return (
              <button key={p.plan} type="button" disabled={disabled}
                onClick={() => setSelected(p.plan)}
                className={`text-left rounded-xl border-2 p-4 transition-colors ${
                  isSelected ? 'border-primary-500 bg-primary-50'
                    : disabled ? 'border-gray-100 bg-gray-50 opacity-70 cursor-not-allowed'
                    : 'border-gray-200 bg-white hover:border-primary-300'
                }`}>
                <div className="flex items-center justify-between">
                  <span className="font-semibold text-gray-900">{p.label}</span>
                  {isCurrent && <span className="text-xs text-primary-700 font-medium">Current</span>}
                  {isSelected && <CheckCircle className="w-4 h-4 text-primary-600" />}
                </div>
                <div className="text-sm text-gray-500 mt-1">{p.description}</div>
                {p.features && (
                  <ul className="mt-2 space-y-0.5 text-xs text-gray-600 list-disc pl-4">
                    {p.features.split('\n').map(f => f.trim()).filter(Boolean).map(f => <li key={f}>{f}</li>)}
                  </ul>
                )}
                {p.plan !== 'CUSTOM' && (
                  <div className="text-xs text-gray-400 mt-2">{p.maxStudiesPerMonth} studies / month</div>
                )}
                {p.plan === 'CUSTOM' ? (
                  <div className="text-sm font-semibold text-gray-900 mt-1">Custom pricing · talk to us</div>
                ) : (
                  <>
                    <div className="text-sm font-semibold text-gray-900 mt-1">{inr(p.monthlyPrice)}/month</div>
                    <div className="text-xs text-gray-500">Extra study {inr(p.extraStudyPrice)}</div>
                    <div className="text-xs text-gray-500">
                      {p.maxCenters} center{p.maxCenters === 1 ? '' : 's'} · {p.maxRadiologists === 0 ? 'unlimited' : p.maxRadiologists} radiologist{p.maxRadiologists === 1 ? '' : 's'}
                    </div>
                  </>
                )}
              </button>
            )
          })}
        </div>

        {selected && (
          <div className="mt-4 bg-white rounded-xl border border-gray-200 p-5 space-y-3">
            {selected === 'CUSTOM' && (
              <p className="text-sm text-gray-600">
                Tell us your expected studies per month, number of centers and radiologists. We will share a custom quote and set up your plan.
              </p>
            )}
            <div className={selected === 'CUSTOM' ? 'hidden' : ''}>
              <div className="text-sm font-medium text-gray-700 mb-2">Reporting mode</div>
              <div className="grid sm:grid-cols-2 gap-3">
                {[
                  { on: true, title: 'Workstation', desc: data.workstationEnabled
                      ? 'DICOM viewer + report · already installed'
                      : `DICOM viewer + report · ${inr(data.workstationInstallationPrice)} one-time installation` },
                  { on: false, title: 'Report editor only', desc: 'No viewer · no extra charge' },
                ].map(o => (
                  <button key={o.title} type="button" onClick={() => setWantWorkstation(o.on)}
                    className={`text-left rounded-lg border-2 p-3 ${ws === o.on ? 'border-primary-500 bg-primary-50' : 'border-gray-200 hover:border-primary-300'}`}>
                    <div className="text-sm font-semibold text-gray-900">{o.title}</div>
                    <div className="text-xs text-gray-500">{o.desc}</div>
                  </button>
                ))}
              </div>
              <div className="mt-3 grid sm:grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">
                    Extra centers · {inr(data.extraCenterPrice)} one-time each
                  </label>
                  <input type="number" min={0} value={centers}
                    onChange={e => setWantCenters(Math.max(0, Number(e.target.value) || 0))}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm" />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">
                    Extra radiologists · {inr(data.extraRadiologistPrice)}/month each
                  </label>
                  <input type="number" min={0} value={unlimitedRads ? 0 : rads} disabled={unlimitedRads}
                    onChange={e => setWantRads(Math.max(0, Number(e.target.value) || 0))}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm disabled:bg-gray-50" />
                  {unlimitedRads && <p className="text-xs text-gray-400 mt-1">Unlimited on this plan</p>}
                </div>
              </div>
              <div className="mt-3">
                <label className="block text-xs font-medium text-gray-600 mb-1">Image storage</label>
                <select value={wantRetention ?? data.storageRetention}
                  onChange={e => setWantRetention(e.target.value as StorageRetention)}
                  className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm">
                  {data.retentionOptions.map(o => (
                    <option key={o.retention} value={o.retention}>
                      {o.label}{Number(o.pricePerStudy) > 0 ? ` · ${inr(o.pricePerStudy)} per study` : ' (included)'}
                    </option>
                  ))}
                </select>
              </div>
              <div className="mt-3 flex justify-between bg-gray-50 border border-gray-200 rounded-lg px-4 py-2 text-sm">
                <span className="text-gray-600">
                  New monthly charge (storage is charged per study)
                  {ws && !data.workstationEnabled && <> + {inr(data.workstationInstallationPrice)} one-time installation</>}
                  {centers > data.extraBranches && <> + {inr(Number(data.extraCenterPrice) * (centers - data.extraBranches))} one-time for new centers</>}
                </span>
                <span className="font-bold text-gray-900">{inr(selectedPrice)}/month</span>
              </div>
            </div>
            <label className="block text-sm font-medium text-gray-700">
              Note for our team (optional)
            </label>
            <textarea value={note} onChange={e => setNote(e.target.value)} maxLength={1000} rows={3}
              placeholder="For example: billing contact, preferred start date, number of months"
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-primary-500" />
            <div className="flex gap-2">
              <button onClick={() => requestMut.mutate()} disabled={requestMut.isPending}
                className="btn-primary">
                {requestMut.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <Send className="w-4 h-4" />}
                {selected === 'CUSTOM' ? 'Request a custom quote' : `Request ${selectedOption?.label ?? planLabelMap[selected] ?? selected} plan`}
              </button>
              <button onClick={() => { setSelected(null); setNote(''); setWantWorkstation(null); setWantCenters(null); setWantRads(null); setWantRetention(null) }}
                className="text-sm text-gray-600 px-3 py-2">Cancel</button>
            </div>
            <p className="text-xs text-gray-500">
              Your request goes to the LabNexa team. The new plan and its study limit start as soon as it is approved.
            </p>
          </div>
        )}
      </div>

      {/* History */}
      {data.history.length > 0 && (
        <div className="bg-white rounded-xl border border-gray-200">
          <div className="px-5 py-3 border-b border-gray-100 text-sm font-semibold text-gray-900">Request history</div>
          <ul className="divide-y divide-gray-100">
            {data.history.map(r => (
              <li key={r.id} className="px-5 py-3 text-sm flex flex-wrap items-center gap-3">
                <span className="text-gray-900">
                  {r.currentPlanLabel ?? planLabelMap[r.currentPlan] ?? r.currentPlan} → {r.requestedPlanLabel ?? planLabelMap[r.requestedPlan] ?? r.requestedPlan}
                  {r.currentWorkstation !== r.requestedWorkstation &&
                    <span className="text-gray-500"> · {r.requestedWorkstation ? 'add workstation' : 'remove workstation'}</span>}
                  {r.requestedExtraBranches != null && r.requestedExtraBranches !== r.currentExtraBranches &&
                    <span className="text-gray-500"> · extra centers {r.currentExtraBranches ?? 0} → {r.requestedExtraBranches}</span>}
                  {r.requestedRetention && r.requestedRetention !== r.currentRetention &&
                    <span className="text-gray-500"> · storage {RETENTION_LABEL[r.currentRetention ?? 'DAYS_10']} → {RETENTION_LABEL[r.requestedRetention]}</span>}
                  {r.requestedExtraRadiologists != null && r.requestedExtraRadiologists !== r.currentExtraRadiologists &&
                    <span className="text-gray-500"> · extra radiologists {r.currentExtraRadiologists ?? 0} → {r.requestedExtraRadiologists}</span>}
                </span>
                <span className={`text-xs font-semibold px-2 py-0.5 rounded-full ${statusStyle[r.status]}`}>{r.status}</span>
                <span className="text-gray-400">{fmtDateTime(r.createdAt)}</span>
                {r.adminNote && <span className="w-full text-gray-500">Note: {r.adminNote}</span>}
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  )
}
