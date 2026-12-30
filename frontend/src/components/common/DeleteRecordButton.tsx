import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Trash2, Loader2 } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'
import { useAuthStore } from '../../store/authStore'
import Modal from './Modal'
import type { DeletionTarget } from '../../types'

interface Props {
  targetType: DeletionTarget
  targetId: number
  /** Shown in the dialog, e.g. "Patient P0012 · Ramesh Kumar" */
  label: string
  /** Query keys to refresh after a delete or request */
  refresh?: string[]
  className?: string
}

const what: Record<DeletionTarget, string> = { PATIENT: 'patient', STUDY: 'study', REPORT: 'report' }

const warning: Record<DeletionTarget, string> = {
  PATIENT: 'This permanently deletes the patient with all their studies, reports and bills.',
  STUDY: 'This permanently deletes the study with its report and bill.',
  REPORT: 'This permanently deletes the report. The study goes back to the worklist to be reported again.',
}

function errMsg(e: unknown, fallback: string) {
  return (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? fallback
}

/**
 * Center admin / branch manager: deletes the record after confirmation.
 * Other center users: sends a deletion request to their branch manager (center admin if the branch has none).
 */
export default function DeleteRecordButton({ targetType, targetId, label, refresh = [], className }: Props) {
  const { user } = useAuthStore()
  const qc = useQueryClient()
  // Center admin deletes anything; a branch manager deletes records of their own branch
  // (the server refuses other branches' records with a clear message).
  const isAdmin = user?.role === 'CENTER_ADMIN' || user?.role === 'BRANCH_ADMIN'
  const [open, setOpen] = useState(false)
  const [reason, setReason] = useState('')
  const [deleteImages, setDeleteImages] = useState(true)
  const [confirmText, setConfirmText] = useState('')

  const close = () => { setOpen(false); setReason(''); setConfirmText(''); setDeleteImages(true) }

  const mutation = useMutation({
    mutationFn: () => isAdmin
      ? api.post(`/deletions/${targetType}/${targetId}`, { reason: reason.trim(), deleteImages })
      : api.post('/deletion-requests', { targetType, targetId, reason: reason.trim() }),
    onSuccess: () => {
      toast.success(isAdmin
        ? `${what[targetType][0].toUpperCase()}${what[targetType].slice(1)} deleted`
        : 'Deletion request sent to your branch manager')
      refresh.forEach(k => qc.invalidateQueries({ queryKey: [k] }))
      qc.invalidateQueries({ queryKey: ['deletion-requests'] })
      close()
    },
    onError: (e) => toast.error(errMsg(e, isAdmin ? 'Could not delete' : 'Could not send the request')),
  })

  const canSubmit = reason.trim().length >= 3 && (!isAdmin || confirmText.trim().toUpperCase() === 'DELETE')

  return (
    <>
      <button type="button" onClick={() => setOpen(true)} title={isAdmin ? `Delete ${what[targetType]}` : 'Request deletion'}
        className={className ?? 'inline-flex items-center gap-1 text-red-600 hover:text-red-800 text-xs font-medium'}>
        <Trash2 className="w-3 h-3" /> {isAdmin ? 'Delete' : 'Request delete'}
      </button>

      <Modal open={open} onClose={close} title={isAdmin ? `Delete ${what[targetType]}` : `Request ${what[targetType]} deletion`}>
        <div className="space-y-4">
          <div className="text-sm font-medium text-gray-900">{label}</div>
          {isAdmin ? (
            <div className="bg-red-50 border border-red-200 text-red-800 text-sm rounded-lg px-3 py-2">
              {warning[targetType]} This cannot be undone. A copy of the details is kept in the audit log.
            </div>
          ) : (
            <p className="text-sm text-gray-600">
              Your branch manager will review this request (the center admin, if your branch has no manager). Nothing is deleted until they approve it.
            </p>
          )}

          <div>
            <label className="label">Reason *</label>
            <textarea value={reason} onChange={e => setReason(e.target.value)} rows={3} maxLength={1000}
              className="input resize-none" placeholder="For example: duplicate entry, wrong patient selected" />
          </div>

          {isAdmin && targetType !== 'REPORT' && (
            <label className="flex items-start gap-2 text-sm text-gray-700">
              <input type="checkbox" className="mt-0.5" checked={deleteImages} onChange={e => setDeleteImages(e.target.checked)} />
              Also delete the DICOM images from PACS
            </label>
          )}

          {isAdmin && (
            <div>
              <label className="label">Type DELETE to confirm</label>
              <input value={confirmText} onChange={e => setConfirmText(e.target.value)} className="input" placeholder="DELETE" />
            </div>
          )}

          <div className="flex justify-end gap-2 pt-1">
            <button type="button" onClick={close} className="btn-secondary">Cancel</button>
            <button type="button" onClick={() => mutation.mutate()} disabled={!canSubmit || mutation.isPending}
              className="btn-danger gap-1.5 disabled:opacity-50">
              {mutation.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <Trash2 className="w-4 h-4" />}
              {isAdmin ? 'Delete permanently' : 'Send request'}
            </button>
          </div>
        </div>
      </Modal>
    </>
  )
}
