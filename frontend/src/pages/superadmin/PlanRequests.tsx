import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Crown, Check, X, Loader2 } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'
import type { CenterPlan, PlanRequest, PlanRequestStatus } from '../../types'
import { RETENTION_LABEL } from '../../types'
import { fmtDateTime } from '../../utils/date'

const planLabelMap: Record<string, string> = {
  TRIAL: 'Trial', STARTER: 'Starter', PROFESSIONAL: 'Professional', ENTERPRISE: 'Enterprise', CUSTOM: 'Custom',
}

const inr = (v: number | null | undefined) => `₹${Number(v ?? 0).toLocaleString('en-IN')}`
const wsText = (v: boolean | null) => (v === false ? 'Editor only' : 'Workstation')

const statusStyle: Record<PlanRequestStatus, string> = {
  PENDING: 'bg-amber-100 text-amber-700',
  APPROVED: 'bg-green-100 text-green-700',
  REJECTED: 'bg-red-100 text-red-700',
  CANCELLED: 'bg-gray-100 text-gray-600',
}

function errMsg(e: unknown, fallback: string) {
  return (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? fallback
}

export default function PlanRequests() {
  const qc = useQueryClient()
  const [filter, setFilter] = useState<PlanRequestStatus | ''>('PENDING')
  const [reviewing, setReviewing] = useState<{ req: PlanRequest; action: 'approve' | 'reject' } | null>(null)
  const [months, setMonths] = useState(1)
  const [adminNote, setAdminNote] = useState('')

  const { data = [], isLoading } = useQuery<PlanRequest[]>({
    queryKey: ['plan-requests', filter],
    queryFn: () => api.get('/admin/plan-requests', { params: filter ? { status: filter } : {} }).then(r => r.data),
  })

  const reviewMut = useMutation({
    mutationFn: () => api.post(`/admin/plan-requests/${reviewing!.req.id}/${reviewing!.action}`,
      { months: reviewing!.action === 'approve' ? months : null, adminNote: adminNote || null }),
    onSuccess: () => {
      toast.success(reviewing!.action === 'approve' ? 'Plan approved and applied to the center' : 'Request rejected')
      setReviewing(null); setAdminNote(''); setMonths(1)
      qc.invalidateQueries({ queryKey: ['plan-requests'] })
      qc.invalidateQueries({ queryKey: ['plan-requests-count'] })
      qc.invalidateQueries({ queryKey: ['admin-centers'] })
    },
    onError: (e) => toast.error(errMsg(e, 'Could not update the request')),
  })

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <Crown className="w-6 h-6 text-primary-600" />
          <div>
            <h1 className="text-xl font-bold text-gray-900">Plan Requests</h1>
            <p className="text-sm text-gray-500">Plan changes and renewals requested by center admins</p>
          </div>
        </div>
        <select value={filter} onChange={e => setFilter(e.target.value as PlanRequestStatus | '')}
          className="border border-gray-300 rounded-lg px-3 py-2 text-sm">
          <option value="PENDING">Pending</option>
          <option value="APPROVED">Approved</option>
          <option value="REJECTED">Rejected</option>
          <option value="CANCELLED">Cancelled</option>
          <option value="">All</option>
        </select>
      </div>

      <div className="bg-white rounded-xl border border-gray-200 overflow-x-auto">
        {isLoading ? (
          <div className="p-10 text-center text-gray-400">Loading…</div>
        ) : data.length === 0 ? (
          <div className="p-10 text-center text-gray-400">No requests</div>
        ) : (
          <table className="w-full text-sm">
            <thead className="bg-gray-50 text-gray-500 text-xs uppercase">
              <tr>
                <th className="text-left px-4 py-3">Center</th>
                <th className="text-left px-4 py-3">Change</th>
                <th className="text-left px-4 py-3">Requested</th>
                <th className="text-left px-4 py-3">Note</th>
                <th className="text-left px-4 py-3">Status</th>
                <th className="px-4 py-3" />
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-100">
              {data.map(r => (
                <tr key={r.id}>
                  <td className="px-4 py-3 font-medium text-gray-900">{r.centerName}</td>
                  <td className="px-4 py-3">
                    {r.currentPlanLabel ?? planLabelMap[r.currentPlan] ?? r.currentPlan} → <span className="font-semibold">{r.requestedPlanLabel ?? planLabelMap[r.requestedPlan] ?? r.requestedPlan}</span>
                    <div className="text-xs text-gray-500">
                      {r.currentWorkstation !== r.requestedWorkstation
                        ? <>{wsText(r.currentWorkstation)} → <span className="font-medium">{wsText(r.requestedWorkstation)}</span></>
                        : wsText(r.requestedWorkstation)}
                      {r.requestedPlan === 'CUSTOM' ? ' · quote needed' : <>{' · '}{inr(r.requestedMonthlyPrice)}/mo</>}
                    </div>
                    {r.requestedRetention && (
                      <div className="text-xs text-gray-500">
                        Storage {RETENTION_LABEL[r.currentRetention ?? 'MONTH_1']} → {RETENTION_LABEL[r.requestedRetention]}
                        {Number(r.requestedStoragePricePerStudy) > 0 && ` · ${inr(r.requestedStoragePricePerStudy)}/study`}
                      </div>
                    )}
                    {(r.requestedExtraBranches ?? 0) + (r.requestedExtraRadiologists ?? 0) > 0 && (
                      <div className="text-xs text-gray-500">
                        Extra centers {r.currentExtraBranches ?? 0} → {r.requestedExtraBranches ?? 0}
                        {' · '}Extra radiologists {r.currentExtraRadiologists ?? 0} → {r.requestedExtraRadiologists ?? 0}
                      </div>
                    )}
                  </td>
                  <td className="px-4 py-3 text-gray-500">
                    {fmtDateTime(r.createdAt)}
                    {r.requestedByName && <div className="text-xs">by {r.requestedByName}</div>}
                  </td>
                  <td className="px-4 py-3 text-gray-600 max-w-xs">
                    {r.note ?? '—'}
                    {r.adminNote && <div className="text-xs text-gray-400 mt-1">Admin: {r.adminNote}</div>}
                  </td>
                  <td className="px-4 py-3">
                    <span className={`text-xs font-semibold px-2 py-0.5 rounded-full ${statusStyle[r.status]}`}>{r.status}</span>
                    {r.approvedMonths && <div className="text-xs text-gray-400 mt-1">{r.approvedMonths} month(s){r.approvedAmount != null && ` · ${inr(r.approvedAmount)}`}</div>}
                  </td>
                  <td className="px-4 py-3 text-right whitespace-nowrap">
                    {r.status === 'PENDING' && (
                      <>
                        <button onClick={() => setReviewing({ req: r, action: 'approve' })}
                          className="inline-flex items-center gap-1 text-green-700 hover:text-green-900 mr-3">
                          <Check className="w-4 h-4" /> Approve
                        </button>
                        <button onClick={() => setReviewing({ req: r, action: 'reject' })}
                          className="inline-flex items-center gap-1 text-red-600 hover:text-red-800">
                          <X className="w-4 h-4" /> Reject
                        </button>
                      </>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {reviewing && (
        <div className="fixed inset-0 bg-black/40 z-40 flex items-center justify-center p-4">
          <div className="bg-white rounded-xl w-full max-w-md p-6 space-y-4">
            <h2 className="text-lg font-semibold text-gray-900">
              {reviewing.action === 'approve' ? 'Approve' : 'Reject'} request from {reviewing.req.centerName}
            </h2>
            <p className="text-sm text-gray-600">
              {reviewing.req.currentPlanLabel ?? reviewing.req.currentPlan} → {reviewing.req.requestedPlanLabel ?? reviewing.req.requestedPlan}
              {' · '}{wsText(reviewing.req.requestedWorkstation)}
            </p>
            {reviewing.action === 'approve' && reviewing.req.requestedPlan === 'CUSTOM' && (
              <p className="text-sm text-amber-800 bg-amber-50 border border-amber-200 rounded-lg px-3 py-2">
                Approving only closes this request. Agree the terms with the center, then open{' '}
                <a href={`/admin/centers/${reviewing.req.centerId}/edit`} className="font-semibold underline">the center</a>,
                choose the Custom plan and set its prices and limits.
              </p>
            )}
            {reviewing.action === 'approve' && reviewing.req.requestedPlan !== 'CUSTOM' && (
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Plan period</label>
                <select value={months} onChange={e => setMonths(Number(e.target.value))}
                  className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm">
                  {[1, 3, 6, 12].map(m => <option key={m} value={m}>{m} month{m > 1 ? 's' : ''}</option>)}
                </select>
                <div className="mt-2 flex items-center justify-between bg-gray-50 border border-gray-200 rounded-lg px-3 py-2 text-sm">
                  <span className="text-gray-600">
                    {inr(reviewing.req.requestedMonthlyPrice)}/mo × {months}
                    {Number(reviewing.req.oneTimeCharge) > 0 && <> + {inr(reviewing.req.oneTimeCharge)} installation</>}
                  </span>
                  <span className="font-bold text-gray-900">
                    {inr(Number(reviewing.req.requestedMonthlyPrice ?? 0) * months + Number(reviewing.req.oneTimeCharge ?? 0))}
                  </span>
                </div>
                <p className="text-xs text-gray-500 mt-1">
                  The center moves to this plan today, with the plan's study limit, reporting mode and status Active.
                </p>
              </div>
            )}
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Note to the center (optional)</label>
              <textarea value={adminNote} onChange={e => setAdminNote(e.target.value)} rows={3} maxLength={1000}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm" />
            </div>
            <div className="flex justify-end gap-2">
              <button onClick={() => { setReviewing(null); setAdminNote('') }}
                className="text-sm text-gray-600 px-3 py-2">Cancel</button>
              <button onClick={() => reviewMut.mutate()} disabled={reviewMut.isPending}
                className={`inline-flex items-center gap-2 text-white text-sm font-medium px-4 py-2 rounded-lg disabled:opacity-60 ${
                  reviewing.action === 'approve' ? 'bg-green-600 hover:bg-green-700' : 'bg-red-600 hover:bg-red-700'
                }`}>
                {reviewMut.isPending && <Loader2 className="w-4 h-4 animate-spin" />}
                {reviewing.action === 'approve' ? 'Approve and apply' : 'Reject'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
