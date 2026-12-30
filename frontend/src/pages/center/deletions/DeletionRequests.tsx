import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Trash2, Check, X, Loader2 } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../../services/api'
import Modal from '../../../components/common/Modal'
import type { DeletionRequestItem, DeletionRequestStatus, DeletionTarget } from '../../../types'
import { fmtDateTime } from '../../../utils/date'
import { useAuthStore } from '../../../store/authStore'

const typeLabel: Record<DeletionTarget, string> = { PATIENT: 'Patient', STUDY: 'Study', REPORT: 'Report' }

const statusStyle: Record<DeletionRequestStatus, string> = {
  PENDING: 'bg-amber-100 text-amber-700',
  APPROVED: 'bg-green-100 text-green-700',
  REJECTED: 'bg-red-100 text-red-700',
  CANCELLED: 'bg-gray-100 text-gray-600',
}

function errMsg(e: unknown, fallback: string) {
  return (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? fallback
}

export default function DeletionRequests() {
  const qc = useQueryClient()
  const isBranchManager = useAuthStore(s => s.user?.role === 'BRANCH_ADMIN')
  const [filter, setFilter] = useState<DeletionRequestStatus | ''>('PENDING')
  const [reviewing, setReviewing] = useState<{ req: DeletionRequestItem; action: 'approve' | 'reject' } | null>(null)
  const [note, setNote] = useState('')
  const [deleteImages, setDeleteImages] = useState(true)

  const { data = [], isLoading } = useQuery<DeletionRequestItem[]>({
    queryKey: ['deletion-requests', filter],
    queryFn: () => api.get('/deletion-requests', { params: filter ? { status: filter } : {} }).then(r => r.data),
  })

  const close = () => { setReviewing(null); setNote(''); setDeleteImages(true) }

  const reviewMut = useMutation({
    mutationFn: () => api.post(`/deletion-requests/${reviewing!.req.id}/${reviewing!.action}`,
      { note: note.trim(), deleteImages }),
    onSuccess: () => {
      toast.success(reviewing!.action === 'approve' ? 'Approved and deleted' : 'Request rejected')
      ;['deletion-requests', 'patients', 'studies', 'pending-approvals', 'approved-reports', 'billing-list', 'dashboard']
        .forEach(k => qc.invalidateQueries({ queryKey: [k] }))
      close()
    },
    onError: (e) => toast.error(errMsg(e, 'Could not update the request')),
  })

  return (
    <div>
      <div className="page-header">
        <div className="flex items-center gap-3">
          <Trash2 className="w-6 h-6 text-red-600" />
          <div>
            <h1 className="page-title">Deletion Requests</h1>
            <p className="text-sm text-gray-500">
              {isBranchManager
                ? 'Requests from your branch team to delete patients, studies or reports'
                : 'Requests for center-level records and branches that have no branch manager. Branch requests are decided by that branch\'s manager.'}
            </p>
          </div>
        </div>
        <select value={filter} onChange={e => setFilter(e.target.value as DeletionRequestStatus | '')} className="input w-40">
          <option value="PENDING">Pending</option>
          <option value="APPROVED">Approved</option>
          <option value="REJECTED">Rejected</option>
          <option value="CANCELLED">Cancelled</option>
          <option value="">All</option>
        </select>
      </div>

      <div className="card">
        <div className="table-container">
          <table className="table">
            <thead>
              <tr>
                {['Type', 'Record', 'Branch', 'Reason', 'Requested by', 'Status', 'Actions'].map(h => <th key={h} className="th">{h}</th>)}
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-50">
              {isLoading ? (
                <tr><td colSpan={7} className="td text-center py-10 text-gray-400">Loading…</td></tr>
              ) : data.length === 0 ? (
                <tr><td colSpan={7} className="td text-center py-10 text-gray-400">No requests</td></tr>
              ) : data.map(r => (
                <tr key={r.id} className="hover:bg-gray-50">
                  <td className="td font-medium">{typeLabel[r.targetType]}</td>
                  <td className="td text-gray-700">{r.targetLabel ?? `#${r.targetId}`}</td>
                  <td className="td text-gray-500 text-xs">{r.branchName ?? 'Center level'}</td>
                  <td className="td text-gray-600 max-w-xs">
                    {r.reason}
                    {r.reviewNote && (
                      <div className="text-xs text-gray-400 mt-1">
                        {r.reviewedByName ?? 'Reviewer'}: {r.reviewNote}
                      </div>
                    )}
                  </td>
                  <td className="td text-gray-500 text-xs">
                    {r.requestedByName ?? '—'}
                    <div>{fmtDateTime(r.createdAt)}</div>
                  </td>
                  <td className="td">
                    <span className={`text-xs font-semibold px-2 py-0.5 rounded-full ${statusStyle[r.status]}`}>{r.status}</span>
                  </td>
                  <td className="td whitespace-nowrap">
                    {r.status === 'PENDING' && (
                      <div className="flex gap-3">
                        <button onClick={() => setReviewing({ req: r, action: 'approve' })}
                          className="inline-flex items-center gap-1 text-red-600 hover:text-red-800 text-xs font-medium">
                          <Check className="w-3.5 h-3.5" /> Approve & delete
                        </button>
                        <button onClick={() => setReviewing({ req: r, action: 'reject' })}
                          className="inline-flex items-center gap-1 text-gray-600 hover:text-gray-900 text-xs font-medium">
                          <X className="w-3.5 h-3.5" /> Reject
                        </button>
                      </div>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      <Modal open={!!reviewing} onClose={close}
        title={reviewing?.action === 'approve' ? 'Approve and delete' : 'Reject request'}>
        {reviewing && (
          <div className="space-y-4">
            <div className="text-sm font-medium text-gray-900">{reviewing.req.targetLabel}</div>
            <div className="text-sm text-gray-600">Reason: {reviewing.req.reason}</div>
            {reviewing.action === 'approve' && (
              <div className="bg-red-50 border border-red-200 text-red-800 text-sm rounded-lg px-3 py-2">
                This permanently deletes the {typeLabel[reviewing.req.targetType].toLowerCase()}
                {reviewing.req.targetType === 'PATIENT' && ' with all their studies, reports and bills'}
                {reviewing.req.targetType === 'STUDY' && ' with its report and bill'}. This cannot be undone.
              </div>
            )}
            {reviewing.action === 'approve' && reviewing.req.targetType !== 'REPORT' && (
              <label className="flex items-start gap-2 text-sm text-gray-700">
                <input type="checkbox" className="mt-0.5" checked={deleteImages} onChange={e => setDeleteImages(e.target.checked)} />
                Also delete the DICOM images from PACS
              </label>
            )}
            <div>
              <label className="label">
                {reviewing.action === 'approve' ? 'Reason for approving' : 'Reason for rejecting'} <span className="text-red-500">*</span>
              </label>
              <textarea value={note} onChange={e => setNote(e.target.value)} rows={2} maxLength={1000}
                className="input resize-none" placeholder="The requester will see this" />
            </div>
            <div className="flex justify-end gap-2">
              <button onClick={close} className="btn-secondary">Cancel</button>
              <button onClick={() => reviewMut.mutate()} disabled={reviewMut.isPending || !note.trim()}
                className={`${reviewing.action === 'approve' ? 'btn-danger' : 'btn-secondary'} gap-1.5`}>
                {reviewMut.isPending && <Loader2 className="w-4 h-4 animate-spin" />}
                {reviewing.action === 'approve' ? 'Delete permanently' : 'Reject'}
              </button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  )
}
