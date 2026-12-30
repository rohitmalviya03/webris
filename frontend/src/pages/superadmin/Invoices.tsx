import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Download, Mail, Check, RotateCcw, Loader2, Link2, X, CalendarClock, RefreshCw, Copy } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'
import type { PaymentMethod, PlanInvoice } from '../../types'
import { PAYMENT_METHOD_LABEL } from '../../types'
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
  const [pay, setPay] = useState({ method: 'UPI' as PaymentMethod, reference: '', amount: '', paidOn: '', note: '' })
  const [rejecting, setRejecting] = useState<PlanInvoice | null>(null)
  const [reason, setReason] = useState('')
  const [dueFor, setDueFor] = useState<PlanInvoice | null>(null)
  const [due, setDue] = useState('')
  const today = new Date().toISOString().slice(0, 10)

  const openRecord = (i: PlanInvoice) => {
    const claim = i.claimStatus === 'PENDING'
    setPay({
      method: (claim && i.claimMethod) || 'UPI',
      reference: (claim && i.claimRef) || '',
      amount: String(Number(claim && i.claimAmount ? i.claimAmount : i.total)),
      paidOn: (claim && i.claimPaidOn) || today,
      note: '',
    })
    setPaying(i)
  }
  const done = (msg: string) => { qc.invalidateQueries({ queryKey: ['admin-invoices'] }); qc.invalidateQueries({ queryKey: ['admin-emails'] }); toast.success(msg) }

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
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['admin-invoices'] }); toast.success('Invoice updated') },
    onError: (e) => toast.error(errMsg(e, 'Could not update the invoice')),
  })
  const recordMut = useMutation({
    mutationFn: (id: number) => api.post(`/admin/invoices/${id}/record-payment`, pay),
    onSuccess: () => { setPaying(null); done('Marked paid. The receipt is on its way to the centre.') },
    onError: (e) => toast.error(errMsg(e, 'Could not record the payment')),
  })
  const linkMut = useMutation({
    mutationFn: (id: number) => api.post(`/admin/invoices/${id}/payment-link`).then(r => r.data as { paid: boolean; url: string | null; online: boolean; queued: boolean }),
    onSuccess: (r) => {
      qc.invalidateQueries({ queryKey: ['admin-invoices'] }); qc.invalidateQueries({ queryKey: ['admin-emails'] })
      if (r.paid) { toast.success('Razorpay already has this payment, so the invoice is now marked paid.'); return }
      if (!r.queued) { toast.error('Email is not set up on the server, so nothing was sent.' + (r.url ? ' Copy the link from the invoice row instead.' : '')); return }
      toast.success(r.online ? 'Payment link emailed to the centre' : 'Payment request emailed (online payment is not set up, so it has UPI, bank and cheque details)')
    },
    onError: (e) => toast.error(errMsg(e, 'Could not send the payment link')),
  })
  const rejectMut = useMutation({
    mutationFn: (id: number) => api.post(`/admin/invoices/${id}/reject-payment`, { reason }),
    onSuccess: () => { setRejecting(null); setReason(''); done('The centre has been told the payment could not be confirmed') },
    onError: (e) => toast.error(errMsg(e, 'Could not update the payment')),
  })
  const dueMut = useMutation({
    mutationFn: (id: number) => api.post(`/admin/invoices/${id}/due-date`, { dueDate: due }),
    onSuccess: () => { setDueFor(null); done('Due date changed') },
    onError: (e) => toast.error(errMsg(e, 'Could not change the due date')),
  })
  const checkMut = useMutation({
    mutationFn: (id: number) => api.post<PlanInvoice>(`/admin/invoices/${id}/check-payment`).then(r => r.data),
    onSuccess: (r) => { qc.invalidateQueries({ queryKey: ['admin-invoices'] }); r.status === 'PAID' ? toast.success('Paid on Razorpay. Marked paid.') : toast('No payment on Razorpay yet', { icon: 'ℹ️' }) },
    onError: (e) => toast.error(errMsg(e, 'Could not check Razorpay')),
  })
  const toCheck = invoices.filter(i => i.status === 'UNPAID' && i.claimStatus === 'PENDING')
  const emailMut = useMutation({
    mutationFn: (id: number) => api.post(`/admin/invoices/${id}/email`).then(r => r.data as { queued: boolean }),
    onSuccess: (r) => {
      qc.invalidateQueries({ queryKey: ['admin-emails'] })
      if (r.queued) toast.success('Invoice email is on its way')
      else toast.error('Email is not set up on the server, so nothing was sent')
    },
    onError: (e) => toast.error(errMsg(e, 'Could not send the email')),
  })

  const dueTotal = invoices.filter(i => i.status === 'UNPAID').reduce((s, i) => s + Number(i.total), 0)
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
          {toCheck.length > 0 && (
            <div className="mb-5 rounded-xl border border-sky-200 bg-sky-50 px-4 py-3 text-sm text-sky-900">
              <b>{toCheck.length} payment{toCheck.length === 1 ? '' : 's'} reported by centres</b> to check: {toCheck.map(i => `${i.centerName} (${i.invoiceNo})`).join(', ')}.
              Confirm once the money is in your account, or reject with a reason.
            </div>
          )}
          <div className="grid sm:grid-cols-3 gap-4 mb-5">
            <div className="card p-5"><p className="text-sm text-gray-500">Invoices</p><p className="mt-2 font-display text-[28px] font-semibold">{invoices.length}</p></div>
            <div className="card p-5"><p className="text-sm text-gray-500">Payment due</p><p className="mt-2 font-display text-[28px] font-semibold text-amber-700">{inr(dueTotal)}</p></div>
            <div className="card p-5"><p className="text-sm text-gray-500">Paid</p><p className="mt-2 font-display text-[28px] font-semibold text-green-700">{inr(paid)}</p></div>
          </div>
          <div className="card">
            <div className="table-container">
              <table className="table">
                <thead>
                  <tr>{['Invoice', 'Centre', 'Date / due', 'For', 'Amount', 'Payment', ''].map(h => <th key={h} className="th">{h}</th>)}</tr>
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
                      <td className="td text-gray-500 text-xs">
                        {fmtDate(i.issueDate)}
                        {i.status === 'UNPAID' && (i.source === 'NEW_CENTER' || i.source === 'PLAN_CHANGE') ? (
                          <div className="text-red-600 font-semibold">due now (prepaid)</div>
                        ) : i.status === 'UNPAID' && i.dueDate && (
                          <div className={i.overdue ? 'text-red-600 font-semibold' : 'text-gray-400'}>due {fmtDate(i.dueDate)}</div>
                        )}
                      </td>
                      <td className="td text-gray-600 text-xs max-w-[190px] whitespace-normal">
                        {i.source === 'NEW_CENTER' ? 'New centre' : i.source === 'RENEWAL' ? 'Renewal' : 'Plan change'}: {i.planLabel}
                        {i.periodStart && i.periodEnd && <div className="text-gray-400">{fmtDate(i.periodStart)} to {fmtDate(i.periodEnd)}</div>}
                      </td>
                      <td className="td tabular-nums font-medium">{inr(i.total)}</td>
                      <td className="td text-xs">
                        <InvoiceStatus status={i.status} overdue={i.overdue} claim={i.claimStatus} />
                        {i.status === 'PAID' && (
                          <div className="text-gray-500 mt-1">
                            {i.paymentMethod && PAYMENT_METHOD_LABEL[i.paymentMethod]}{i.paidOn && `, ${fmtDate(i.paidOn)}`}
                            {i.paymentRef && <div className="text-gray-400 truncate max-w-[200px]" title={i.paymentRef}>ref {i.paymentRef}</div>}
                          </div>
                        )}
                        {i.status === 'UNPAID' && i.claimStatus === 'PENDING' && (
                          <div className="mt-1 text-sky-800">
                            {PAYMENT_METHOD_LABEL[i.claimMethod as PaymentMethod]} {inr(i.claimAmount)}{i.claimPaidOn && `, ${fmtDate(i.claimPaidOn)}`}
                            {i.claimRef && <div>ref {i.claimRef}</div>}
                            {i.claimNote && <div className="text-gray-500">{i.claimNote}</div>}
                            <div className="flex gap-3 mt-1">
                              <button onClick={() => openRecord(i)} className="font-semibold text-green-700 hover:text-green-900">Confirm</button>
                              <button onClick={() => { setRejecting(i); setReason('') }} className="font-semibold text-red-600 hover:text-red-800">Reject</button>
                            </div>
                          </div>
                        )}
                        {i.status === 'UNPAID' && i.claimStatus === 'REJECTED' && <div className="mt-1 text-red-600">Report rejected: {i.claimRejectReason}</div>}
                        {i.status === 'UNPAID' && i.linkSentAt && <div className="mt-1 text-gray-400">Link sent {fmtDate(i.linkSentAt)}</div>}
                        {i.paymentNote && <div className="text-gray-400 mt-1">{i.paymentNote}</div>}
                      </td>
                      <td className="td whitespace-nowrap">
                        <div className="flex items-center gap-3 text-sm">
                          <button title="Download PDF" onClick={() => downloadInvoice(`/admin/invoices/${i.id}/pdf`, i.invoiceNo)}
                            className="text-gray-500 hover:text-primary-700"><Download className="w-4 h-4" /></button>
                          <button title="Email to centre" onClick={() => emailMut.mutate(i.id)} disabled={emailMut.isPending}
                            className="text-gray-500 hover:text-primary-700"><Mail className="w-4 h-4" /></button>
                          {i.status === 'UNPAID' && Number(i.total) > 0 && (
                            <button title="Email a payment link to the centre" onClick={() => linkMut.mutate(i.id)} disabled={linkMut.isPending}
                              className="text-gray-500 hover:text-primary-700"><Link2 className="w-4 h-4" /></button>
                          )}
                          {i.status === 'UNPAID' && i.paymentLinkUrl && (
                            <>
                              <button title="Copy the Razorpay link" onClick={() => navigator.clipboard?.writeText(i.paymentLinkUrl!).then(() => toast.success('Link copied'))}
                                className="text-gray-500 hover:text-primary-700"><Copy className="w-4 h-4" /></button>
                              <button title="Check Razorpay for this payment" onClick={() => checkMut.mutate(i.id)} disabled={checkMut.isPending}
                                className="text-gray-500 hover:text-primary-700"><RefreshCw className="w-4 h-4" /></button>
                            </>
                          )}
                          {i.status === 'UNPAID' && (
                            <button title="Change the due date" onClick={() => { setDueFor(i); setDue(i.dueDate ?? today) }}
                              className="text-gray-500 hover:text-primary-700"><CalendarClock className="w-4 h-4" /></button>
                          )}
                          {i.status === 'UNPAID' ? (
                            <button onClick={() => openRecord(i)} title="Record a payment received"
                              className="inline-flex items-center gap-1 text-green-700 hover:text-green-900 font-medium">
                              <Check className="w-4 h-4" /> Paid
                            </button>
                          ) : i.status === 'CANCELLED' ? null : (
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

      <Modal open={!!paying} onClose={() => setPaying(null)} title={`Record payment for ${paying?.invoiceNo ?? ''}`} size="sm">
        {paying && (
          <div className="space-y-4">
            <p className="text-sm text-gray-600">{paying.centerName}, invoice total {inr(paying.total)}</p>
            <label className="block">
              <span className="label">Paid by</span>
              <select value={pay.method} onChange={e => setPay(p => ({ ...p, method: e.target.value as PaymentMethod }))} className="input">
                {(Object.keys(PAYMENT_METHOD_LABEL) as PaymentMethod[]).map(m => <option key={m} value={m}>{PAYMENT_METHOD_LABEL[m]}</option>)}
              </select>
            </label>
            <label className="block">
              <span className="label">Reference <span className="text-gray-400 font-normal">(UTR, cheque no., receipt no.)</span></span>
              <input value={pay.reference} onChange={e => setPay(p => ({ ...p, reference: e.target.value }))} maxLength={120} className="input" />
            </label>
            <div className="grid grid-cols-2 gap-3">
              <label className="block">
                <span className="label">Amount (₹)</span>
                <input value={pay.amount} onChange={e => setPay(p => ({ ...p, amount: e.target.value }))} inputMode="decimal" className="input" />
              </label>
              <label className="block">
                <span className="label">Received on</span>
                <input type="date" value={pay.paidOn} max={today} onChange={e => setPay(p => ({ ...p, paidOn: e.target.value }))} className="input" />
              </label>
            </div>
            <label className="block">
              <span className="label">Note <span className="text-gray-400 font-normal">(optional)</span></span>
              <input value={pay.note} onChange={e => setPay(p => ({ ...p, note: e.target.value }))} maxLength={300} className="input" />
            </label>
            {Number(pay.amount) > 0 && Number(pay.amount) < Number(paying.total) && (
              <p className="text-xs text-amber-700">This is less than the invoice total. The invoice will still be marked fully paid.</p>
            )}
            <p className="text-xs text-gray-500">The centre gets a receipt email, and any paused work starts again right away.</p>
            <div className="flex justify-end gap-2">
              <button onClick={() => setPaying(null)} className="btn-secondary">Cancel</button>
              <button onClick={() => recordMut.mutate(paying.id)} disabled={recordMut.isPending} className="btn-primary">
                {recordMut.isPending && <Loader2 className="w-4 h-4 animate-spin" />} Mark paid
              </button>
            </div>
          </div>
        )}
      </Modal>

      <Modal open={!!rejecting} onClose={() => setRejecting(null)} title={`Reject reported payment, ${rejecting?.invoiceNo ?? ''}`} size="sm">
        {rejecting && (
          <div className="space-y-4">
            <p className="text-sm text-gray-600">
              {rejecting.centerName} reported {PAYMENT_METHOD_LABEL[rejecting.claimMethod as PaymentMethod]} {inr(rejecting.claimAmount)}
              {rejecting.claimRef && `, ref ${rejecting.claimRef}`}.
            </p>
            <label className="block">
              <span className="label">Reason the centre will see</span>
              <input value={reason} onChange={e => setReason(e.target.value)} maxLength={300} className="input"
                placeholder="e.g. No payment with this UTR has reached our account" autoFocus />
            </label>
            <div className="flex justify-end gap-2">
              <button onClick={() => setRejecting(null)} className="btn-secondary">Cancel</button>
              <button onClick={() => rejectMut.mutate(rejecting.id)} disabled={rejectMut.isPending || !reason.trim()} className="btn-danger inline-flex items-center gap-1.5">
                {rejectMut.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <X className="w-4 h-4" />} Reject
              </button>
            </div>
          </div>
        )}
      </Modal>

      <Modal open={!!dueFor} onClose={() => setDueFor(null)} title={`Due date for ${dueFor?.invoiceNo ?? ''}`} size="sm">
        {dueFor && (
          <div className="space-y-4">
            <p className="text-sm text-gray-600">After this date, if the invoice is still unpaid, {dueFor.centerName} can view and print but cannot add new work.</p>
            <label className="block">
              <span className="label">Due date</span>
              <input type="date" value={due} onChange={e => setDue(e.target.value)} className="input" />
            </label>
            <div className="flex justify-end gap-2">
              <button onClick={() => setDueFor(null)} className="btn-secondary">Cancel</button>
              <button onClick={() => dueMut.mutate(dueFor.id)} disabled={dueMut.isPending || !due} className="btn-primary">
                {dueMut.isPending && <Loader2 className="w-4 h-4 animate-spin" />} Save due date
              </button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  )
}
