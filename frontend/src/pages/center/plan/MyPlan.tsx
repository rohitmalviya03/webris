import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Crown, CheckCircle, Clock, Loader2, X, Send } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../../services/api'
import type { CenterPlan, PlanInfo, PlanRequest } from '../../../types'
import { fmtDateTime } from '../../../utils/date'

const planLabel: Record<CenterPlan, string> = {
  TRIAL: 'Trial', STARTER: 'Starter', PROFESSIONAL: 'Professional', ENTERPRISE: 'Enterprise',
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

  const { data, isLoading } = useQuery<PlanInfo>({
    queryKey: ['my-plan'],
    queryFn: () => api.get('/centers/my/plan').then(r => r.data),
  })

  const requestMut = useMutation({
    mutationFn: () => api.post('/centers/my/plan/requests', { requestedPlan: selected, note: note || null }),
    onSuccess: () => {
      toast.success('Request sent. We will confirm your plan change shortly.')
      setSelected(null); setNote('')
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

  return (
    <div className="max-w-4xl space-y-6">
      <div className="flex items-center gap-3">
        <Crown className="w-6 h-6 text-violet-600" />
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
            <span className={`inline-block mt-2 text-xs font-semibold px-2 py-0.5 rounded-full ${
              expired ? 'bg-red-100 text-red-700'
                : data.subscriptionStatus === 'TRIAL' ? 'bg-blue-100 text-blue-700' : 'bg-green-100 text-green-700'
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
          <div className="h-2 bg-gray-100 rounded-full overflow-hidden">
            <div className={`h-full rounded-full ${usagePct >= 100 ? 'bg-red-500' : usagePct >= 90 ? 'bg-amber-500' : 'bg-violet-500'}`}
              style={{ width: `${usagePct}%` }} />
          </div>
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
            const disabled = !!data.pendingRequest || (isCurrent && !expired)
            const isSelected = selected === p.plan
            return (
              <button key={p.plan} type="button" disabled={disabled}
                onClick={() => setSelected(p.plan)}
                className={`text-left rounded-xl border-2 p-4 transition-colors ${
                  isSelected ? 'border-violet-500 bg-violet-50'
                    : disabled ? 'border-gray-100 bg-gray-50 opacity-70 cursor-not-allowed'
                    : 'border-gray-200 bg-white hover:border-violet-300'
                }`}>
                <div className="flex items-center justify-between">
                  <span className="font-semibold text-gray-900">{p.label}</span>
                  {isCurrent && <span className="text-xs text-violet-700 font-medium">Current</span>}
                  {isSelected && <CheckCircle className="w-4 h-4 text-violet-600" />}
                </div>
                <div className="text-sm text-gray-500 mt-1">{p.description}</div>
                <div className="text-xs text-gray-400 mt-2">
                  {p.maxStudiesPerMonth >= 99999 ? 'Unlimited studies' : `${p.maxStudiesPerMonth} studies / month`}
                </div>
              </button>
            )
          })}
        </div>

        {selected && (
          <div className="mt-4 bg-white rounded-xl border border-gray-200 p-5 space-y-3">
            <label className="block text-sm font-medium text-gray-700">
              Note for our team (optional)
            </label>
            <textarea value={note} onChange={e => setNote(e.target.value)} maxLength={1000} rows={3}
              placeholder="For example: billing contact, preferred start date, number of months"
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-violet-500" />
            <div className="flex gap-2">
              <button onClick={() => requestMut.mutate()} disabled={requestMut.isPending}
                className="inline-flex items-center gap-2 bg-violet-600 hover:bg-violet-700 text-white text-sm font-medium px-4 py-2 rounded-lg disabled:opacity-60">
                {requestMut.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <Send className="w-4 h-4" />}
                Request {planLabel[selected]} plan
              </button>
              <button onClick={() => { setSelected(null); setNote('') }}
                className="text-sm text-gray-600 px-3 py-2">Cancel</button>
            </div>
            <p className="text-xs text-gray-500">
              Your request goes to the WebRIS team. The new plan and its study limit start as soon as it is approved.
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
                <span className="text-gray-900">{planLabel[r.currentPlan]} → {planLabel[r.requestedPlan]}</span>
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
