import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Crown, CheckCircle, Clock, Loader2, X, Send } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../../services/api'
import type { CenterPlan, PlanInfo, PlanRequest, StorageRetention } from '../../../types'
import { RETENTION_LABEL } from '../../../types'
import { fmtDateTime } from '../../../utils/date'

const planLabel: Record<CenterPlan, string> = {
  TRIAL: 'Trial', STARTER: 'Starter', PROFESSIONAL: 'Professional', ENTERPRISE: 'Enterprise', CUSTOM: 'Custom',
}

const inr = (v: number | null | undefined) => `₹${Number(v ?? 0).toLocaleString('en-IN')}`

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

  return (
    <div className="max-w-4xl space-y-6">
      <div className="flex items-center gap-3">
        <Crown className="w-6 h-6 text-primary-600" />
        <div>
          <h1 className="text-xl font-bold text-gray-900">My Plan</h1>
          <p className="text-sm text-gray-500">{data.centerName}</p>
        </div>
      </div>

      {/* Current plan */}
      <div className="bg-white rounded-xl border border-gray-200 p-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <div className="text-xs font-medium text-gray-500 uppercase tracking-wide">Current plan</div>
            <div className="text-2xl font-bold text-gray-900 mt-1">{planLabel[data.plan]}</div>
            <div className="text-sm text-gray-600 mt-1">
              {data.workstationEnabled ? 'Workstation (DICOM viewer + report)' : 'Report editor only'}
              {' · '}<span className="font-semibold text-gray-900">{inr(data.currentMonthlyPrice)}/month</span>
            </div>
            <span className={`inline-block mt-2 text-xs font-semibold px-2 py-0.5 rounded-full ${
              expired ? 'bg-red-100 text-red-700'
                : data.subscriptionStatus === 'TRIAL' ? 'bg-primary-100 text-primary-700' : 'bg-green-100 text-green-700'
            }`}>
              {expired ? 'EXPIRED' : data.subscriptionStatus}
            </span>
          </div>
          <div className="text-sm text-gray-600 space-y-1 text-right">
            {data.planStartDate && <div>Started: <span className="font-medium">{fmtDateTime(data.planStartDate)}</span></div>}
            {data.planEndDate && <div>Ends: <span className="font-medium">{fmtDateTime(data.planEndDate)}</span></div>}
            {data.daysLeft !== null && !expired && (
              <div className={data.daysLeft <= 7 ? 'text-amber-600 font-medium' : ''}>
                {data.daysLeft <= 0 ? 'Ends today' : `${data.daysLeft} day${data.daysLeft === 1 ? '' : 's'} left`}
              </div>
            )}
          </div>
        </div>

        <div className="mt-6">
          <div className="flex justify-between text-sm mb-1.5">
            <span className="text-gray-600">Studies this month</span>
            <span className="font-medium text-gray-900">{data.studiesThisMonth} / {data.maxStudiesPerMonth}</span>
          </div>
          <div className="grid sm:grid-cols-2 gap-3 mb-4 text-sm">
            <div className="bg-gray-50 rounded-lg px-3 py-2">
              <div className="text-gray-500 text-xs">Centers</div>
              <div className="font-medium text-gray-900">
                {data.branchesUsed} of {data.branchesAllowed} in use
                {data.extraBranches > 0 && <span className="text-gray-500 font-normal"> ({data.planBranches} included + {data.extraBranches} extra)</span>}
              </div>
            </div>
            <div className="bg-gray-50 rounded-lg px-3 py-2">
              <div className="text-gray-500 text-xs">Radiologists</div>
              <div className="font-medium text-gray-900">
                {data.maxRadiologists === 0
                  ? `${data.radiologistsUsed} · unlimited`
                  : `${data.radiologistsUsed} of ${data.maxRadiologists} in use`}
                {data.extraRadiologists > 0 && data.maxRadiologists !== 0 &&
                  <span className="text-gray-500 font-normal"> ({data.planRadiologists} included + {data.extraRadiologists} extra)</span>}
              </div>
            </div>
          </div>
          <div className="mb-4 bg-gray-50 rounded-lg px-3 py-2 text-sm flex flex-wrap justify-between gap-2">
            <span>
              <span className="text-gray-500 text-xs block">Image storage</span>
              <span className="font-medium text-gray-900">{data.storageRetentionLabel}</span>
              <span className="text-gray-500">
                {Number(data.storagePricePerStudy) > 0 ? ` · ${inr(data.storagePricePerStudy)} per study` : ' · included'}
              </span>
            </span>
            {Number(data.storageChargesThisMonth) > 0 && (
              <span className="text-right">
                <span className="text-gray-500 text-xs block">Storage this month</span>
                <span className="font-semibold text-gray-900">{inr(data.storageChargesThisMonth)}</span>
              </span>
            )}
          </div>
          {data.extraStudiesThisMonth > 0 && (
            <div className="flex justify-between text-sm mb-1.5 text-amber-700">
              <span>Extra studies this month ({data.extraStudiesThisMonth} × {inr(data.extraStudyPrice)})</span>
              <span className="font-semibold">{inr(data.extraChargesThisMonth)}</span>
            </div>
          )}
          <div className="h-2 bg-gray-100 rounded-full overflow-hidden">
            <div className={`h-full rounded-full ${usagePct >= 100 ? 'bg-red-500' : usagePct >= 90 ? 'bg-amber-500' : 'bg-primary-500'}`}
              style={{ width: `${usagePct}%` }} />
          </div>
          <p className="text-xs text-gray-500 mt-1.5">
            {Number(data.extraStudyPrice) > 0
              ? `After ${data.maxStudiesPerMonth} studies, each extra study is charged ${inr(data.extraStudyPrice)}.`
              : 'New studies stop when the monthly limit is reached.'}
          </p>
        </div>
      </div>

      {/* Pending request */}
      {data.pendingRequest && (
        <div className="bg-amber-50 border border-amber-200 rounded-xl p-5 flex items-start gap-3">
          <Clock className="w-5 h-5 text-amber-600 flex-shrink-0 mt-0.5" />
          <div className="flex-1 text-sm text-amber-900">
            <div className="font-semibold">
              Request to move to {planLabel[data.pendingRequest.requestedPlan]} is pending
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
                className="inline-flex items-center gap-2 bg-primary-600 hover:bg-primary-700 text-white text-sm font-medium px-4 py-2 rounded-lg disabled:opacity-60">
                {requestMut.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <Send className="w-4 h-4" />}
                {selected === 'CUSTOM' ? 'Request a custom quote' : `Request ${planLabel[selected]} plan`}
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
                  {planLabel[r.currentPlan]} → {planLabel[r.requestedPlan]}
                  {r.currentWorkstation !== r.requestedWorkstation &&
                    <span className="text-gray-500"> · {r.requestedWorkstation ? 'add workstation' : 'remove workstation'}</span>}
                  {r.requestedExtraBranches != null && r.requestedExtraBranches !== r.currentExtraBranches &&
                    <span className="text-gray-500"> · extra centers {r.currentExtraBranches ?? 0} → {r.requestedExtraBranches}</span>}
                  {r.requestedRetention && r.requestedRetention !== r.currentRetention &&
                    <span className="text-gray-500"> · storage {RETENTION_LABEL[r.currentRetention ?? 'MONTH_1']} → {RETENTION_LABEL[r.requestedRetention]}</span>}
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
