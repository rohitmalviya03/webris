import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Download, Mail, Check, RotateCcw, Loader2 } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'
import type { PlanInvoice } from '../../types'
import { InvoiceStatus, downloadInvoice, fmtDate, inr } from '../../components/common/InvoiceBits'
import Modal from '../../components/common/Modal'
import { fmtDateTime } from '../../utils/date'

interface EmailRow {
  id: number
  centerId: number | null
  type: string
  to: string
  subject: string
  status: 'SENT' | 'FAILED' | 'SKIPPED'
  error: string | null
  createdAt: string
}

const emailStyle: Record<EmailRow['status'], string> = {
  SENT: 'bg-green-100 text-green-700',
  FAILED: 'bg-red-100 text-red-700',
  SKIPPED: 'bg-gray-100 text-gray-600',
}

function errMsg(e: unknown, fallback: string) {
  return (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? fallback
}

/** Super admin: every LabNexa invoice to centers, and the log of emails sent from hello@labnexa.in. */
export default function Invoices() {
  const qc = useQueryClient()
  const [tab, setTab] = useState<'invoices' | 'emails'>('invoices')
  const [paying, setPaying] = useState<PlanInvoice | null>(null)
  const [note, setNote] = useState('')

  const { data: invoices = [], isLoading } = useQuery<PlanInvoice[]>({
    queryKey: ['admin-invoices'],
    queryFn: () => api.get('/admin/invoices').then(r => r.data),
  })
  const { data: emailData } = useQuery<{ configured: boolean; emails: EmailRow[] }>({
    queryKey: ['admin-emails'],
    queryFn: () => api.get('/admin/emails').then(r => r.data),
    refetchInterval: tab === 'emails' ? 15000 : false,
  })

  const statusMut = useMutation({
    mutationFn: ({ id, status, note }: { id: number; status: string; note?: string }) =>
      api.post(`/admin/invoices/${id}/status`, { status, note }),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['admin-invoices'] }); setPaying(null); setNote(''); toast.success('Invoice updated') },
    onError: (e) => toast.error(errMsg(e, 'Could not update the invoice')),
  })
  const emailMut = useMutation({
    mutationFn: (id: number) => api.post(`/admin/invoices/${id}/email`).then(r => r.data as { queued: boolean }),
    onSuccess: (r) => {
      qc.invalidateQueries({ queryKey: ['admin-emails'] })
      if (r.queued) toast.success('Invoice email is on its way')
      else toast.error('Email is not set up on the server, so nothing was sent')
    },
    onError: (e) => toast.error(errMsg(e, 'Could not send the email')),
  })

  const due = invoices.filter(i => i.status === 'UNPAID').reduce((s, i) => s + Number(i.total), 0)
  const paid = invoices.filter(i => i.status === 'PAID').reduce((s, i) => s + Number(i.total), 0)

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-title">Invoices &amp; Emails</h1>
          <p className="text-sm text-gray-500 mt-1">Invoices to centres, and every email sent from hello@labnexa.in</p>
        </div>
      </div>

      {emailData && !emailData.configured && (
        <div className="mb-5 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">
          Email is not set up on the server yet, so welcome emails, invoices and reminders are not being sent.
          Add the hello@labnexa.in SMTP details to the server settings.
        </div>
      )}

      <div className="flex gap-1 bg-gray-100 p-1 rounded-lg w-fit mb-5">
        {([['invoices', 'Invoices'], ['emails', 'Emails']] as const).map(([k, l]) => (
          <button key={k} onClick={() => setTab(k)}
            className={`px-4 py-1.5 rounded-md text-sm font-medium ${tab === k ? 'bg-white shadow-sm text-gray-900' : 'text-gray-500 hover:text-gray-800'}`}>
            {l}
          </button>
        ))}
      </div>

      {tab === 'invoices' ? (
        <>
          <div className="grid sm:grid-cols-3 gap-4 mb-5">
            <div className="card p-5"><p className="text-sm text-gray-500">Invoices</p><p className="mt-2 font-display text-[28px] font-semibold">{invoices.length}</p></div>
            <div className="card p-5"><p className="text-sm text-gray-500">Payment due</p><p className="mt-2 font-display text-[28px] font-semibold text-amber-700">{inr(due)}</p></div>
            <div className="card p-5"><p className="text-sm text-gray-500">Paid</p><p className="mt-2 font-display text-[28px] font-semibold text-green-700">{inr(paid)}</p></div>
          </div>
          <div className="card">
            <div className="table-container">
              <table className="table">
                <thead>
                  <tr>{['Invoice', 'Centre', 'Date', 'For', 'Amount', 'Status', ''].map(h => <th key={h} className="th">{h}</th>)}</tr>
                </thead>
                <tbody className="divide-y divide-gray-100">
                  {isLoading ? (
                    <tr><td colSpan={7} className="td text-center py-10 text-gray-400">Loading…</td></tr>
                  ) : invoices.length === 0 ? (
                    <tr><td colSpan={7} className="td text-center py-10 text-gray-400">No invoices yet. One is made when a centre is created or a plan change is approved.</td></tr>
                  ) : invoices.map(i => (
                    <tr key={i.id} className="hover:bg-gray-50">
                      <td className="td font-medium text-gray-900">{i.invoiceNo}</td>
                      <td className="td">{i.centerName}</td>
                      <td className="td text-gray-500">{fmtDate(i.issueDate)}</td>
                      <td className="td text-gray-600 text-xs">
                        {i.source === 'NEW_CENTER' ? 'New centre' : 'Plan change'}: {i.planLabel}
                        {i.periodStart && i.periodEnd && <div className="text-gray-400">{fmtDate(i.periodStart)} to {fmtDate(i.periodEnd)}</div>}
                      </td>
                      <td className="td tabular-nums font-medium">{inr(i.total)}</td>
                      <td className="td">
                        <InvoiceStatus status={i.status} />
                        {i.paymentNote && <div className="text-xs text-gray-400 mt-1">{i.paymentNote}</div>}
                      </td>
                      <td className="td whitespace-nowrap">
                        <div className="flex items-center gap-3 text-sm">
                          <button title="Download PDF" onClick={() => downloadInvoice(`/admin/invoices/${i.id}/pdf`, i.invoiceNo)}
                            className="text-gray-500 hover:text-primary-700"><Download className="w-4 h-4" /></button>
                          <button title="Email to centre" onClick={() => emailMut.mutate(i.id)} disabled={emailMut.isPending}
                            className="text-gray-500 hover:text-primary-700"><Mail className="w-4 h-4" /></button>
                          {i.status !== 'PAID' ? (
                            <button onClick={() => { setPaying(i); setNote('') }}
                              className="inline-flex items-center gap-1 text-green-700 hover:text-green-900 font-medium">
                              <Check className="w-4 h-4" /> Mark paid
                            </button>
                          ) : (
                            <button onClick={() => statusMut.mutate({ id: i.id, status: 'UNPAID' })}
                              className="inline-flex items-center gap-1 text-gray-500 hover:text-gray-800">
                              <RotateCcw className="w-3.5 h-3.5" /> Undo
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </>
      ) : (
        <div className="card">
          <div className="table-container">
            <table className="table">
              <thead><tr>{['When', 'Type', 'To', 'Subject', 'Result'].map(h => <th key={h} className="th">{h}</th>)}</tr></thead>
              <tbody className="divide-y divide-gray-100">
                {(emailData?.emails ?? []).length === 0 ? (
                  <tr><td colSpan={5} className="td text-center py-10 text-gray-400">No emails yet.</td></tr>
                ) : emailData!.emails.map(e => (
                  <tr key={e.id}>
                    <td className="td text-xs text-gray-500">{fmtDateTime(e.createdAt)}</td>
                    <td className="td text-xs">{e.type.replace(/_/g, ' ').toLowerCase()}</td>
                    <td className="td text-xs text-gray-600 max-w-[220px] truncate" title={e.to}>{e.to}</td>
                    <td className="td text-sm">{e.subject}</td>
                    <td className="td">
                      <span className={`text-xs font-semibold px-2 py-0.5 rounded-full ${emailStyle[e.status]}`}>{e.status.toLowerCase()}</span>
                      {e.error && <div className="text-xs text-red-600 mt-1 max-w-[260px] whitespace-normal">{e.error}</div>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      <Modal open={!!paying} onClose={() => setPaying(null)} title={`Mark ${paying?.invoiceNo ?? ''} as paid`} size="sm">
        {paying && (
          <div className="space-y-4">
            <p className="text-sm text-gray-600">{paying.centerName}, {inr(paying.total)}</p>
            <label className="block">
              <span className="label">Payment reference <span className="text-gray-400 font-normal">(optional)</span></span>
              <input value={note} onChange={e => setNote(e.target.value)} maxLength={300} className="input" placeholder="e.g. UPI ref 4032 1187 or cheque 000231" />
            </label>
            <div className="flex justify-end gap-2">
              <button onClick={() => setPaying(null)} className="btn-secondary">Cancel</button>
              <button onClick={() => statusMut.mutate({ id: paying.id, status: 'PAID', note })} disabled={statusMut.isPending} className="btn-primary">
                {statusMut.isPending && <Loader2 className="w-4 h-4 animate-spin" />} Mark paid
              </button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  )
}
