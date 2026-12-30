import { useEffect, useRef, useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useNavigate, useSearchParams } from 'react-router-dom'
import QRCode from 'qrcode'
import toast from 'react-hot-toast'
import { CreditCard, QrCode, Landmark, FileText, Banknote, Copy, Loader2, RefreshCw, CheckCircle, AlertCircle, Clock, Lock } from 'lucide-react'
import api from '../../../services/api'
import type { PaymentMethod, CenterPaymentStatus, PlanInvoice } from '../../../types'
import { PAYMENT_METHOD_LABEL } from '../../../types'
import { usePaymentStatus } from '../../../components/common/PaymentBanner'
import { fmtDate, inr } from '../../../components/common/InvoiceBits'

type Tab = 'ONLINE' | 'UPI' | 'BANK_TRANSFER' | 'CHEQUE' | 'CASH'

function errMsg(e: unknown, fallback: string) {
  return (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? fallback
}

const today = () => new Date().toISOString().slice(0, 10)

/** Everything a centre admin needs to pay LabNexa: online, UPI QR, bank transfer, cheque or cash. */
export default function PaySection() {
  const qc = useQueryClient()
  const { data } = usePaymentStatus()
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const handled = useRef(false)

  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['payment-status'] })
    qc.invalidateQueries({ queryKey: ['my-invoices'] })
  }

  // Back from Razorpay: confirm the signed result with the server
  useEffect(() => {
    if (handled.current || !params.get('razorpay_payment_link_id')) return
    handled.current = true
    const body: Record<string, string> = {}
    params.forEach((v, k) => { if (k.startsWith('razorpay_')) body[k] = v })
    api.post<PlanInvoice>('/centers/my/invoices/razorpay-return', body)
      .then(r => {
        if (r.data.status === 'PAID') toast.success(`Payment received for ${r.data.invoiceNo}. Thank you.`)
        else toast('Razorpay has not confirmed the payment yet. Check again in a minute.', { icon: '⏳' })
      })
      .catch(e => toast.error(errMsg(e, 'Could not confirm the payment. If money was taken, write to hello@labnexa.in.')))
      .finally(() => { refresh(); navigate('/center/plan', { replace: true }) })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [params])

  const unpaid = data?.unpaid ?? []
  if (!data || unpaid.length === 0) return null

  return (
    <section className={`card overflow-hidden ${data.locked ? 'ring-2 ring-red-300' : ''}`}>
      <div className="px-6 pt-5 pb-4 border-b border-gray-200 flex items-start justify-between gap-4">
        <div>
          <h2 className="text-base font-semibold text-gray-900">Pay now</h2>
          <p className="text-sm text-gray-500 mt-0.5">
            {unpaid.length === 1 ? '1 invoice' : `${unpaid.length} invoices`} to pay, {inr(data.totalDue)} in all
          </p>
        </div>
        {data.locked && (
          <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-red-700 bg-red-50 border border-red-200 rounded-full px-3 py-1">
            <Lock className="w-3.5 h-3.5" /> New work paused
          </span>
        )}
      </div>
      {data.locked && (
        <p className="px-6 pt-4 text-sm text-red-700">
          Invoice {data.blockingInvoiceNo} is not paid yet, so new patients, studies and reports are paused.
          Everything starts again as soon as it is paid{data.claimGraceDays ? `, or for ${data.claimGraceDays} days once you report a UPI, bank, cheque or cash payment while we check it` : ''}.
        </p>
      )}
      <div className="divide-y divide-gray-200">
        {unpaid.map(i => <InvoicePay key={i.id} inv={i} options={data.options!} onDone={refresh} />)}
      </div>
    </section>
  )
}

function InvoicePay({ inv, options, onDone }: { inv: PlanInvoice; options: NonNullable<CenterPaymentStatus['options']>; onDone: () => void }) {
  const tabs: { key: Tab; label: string; icon: typeof CreditCard }[] = []
  if (options.online) tabs.push({ key: 'ONLINE', label: 'Pay online', icon: CreditCard })
  if (options.upiId) tabs.push({ key: 'UPI', label: 'UPI QR', icon: QrCode })
  if (options.bankDetails) tabs.push({ key: 'BANK_TRANSFER', label: 'Bank transfer', icon: Landmark })
  tabs.push({ key: 'CHEQUE', label: 'Cheque', icon: FileText })
  tabs.push({ key: 'CASH', label: 'Cash', icon: Banknote })
  const [tab, setTab] = useState<Tab>(tabs[0].key)
  const [editing, setEditing] = useState(inv.claimStatus !== 'PENDING')
  const purchase = inv.source === 'NEW_CENTER' || inv.source === 'PLAN_CHANGE'

  const onlineMut = useMutation({
    mutationFn: () => api.post(`/centers/my/invoices/${inv.id}/pay-online`).then(r => r.data as { paid: boolean; url?: string }),
    onSuccess: (r) => {
      if (r.paid) { toast.success('This invoice is already paid. Thank you.'); onDone(); return }
      if (r.url) window.location.href = r.url
    },
    onError: (e) => toast.error(errMsg(e, 'Could not open the payment page')),
  })
  const checkMut = useMutation({
    mutationFn: () => api.post<PlanInvoice>(`/centers/my/invoices/${inv.id}/check-payment`).then(r => r.data),
    onSuccess: (r) => {
      if (r.status === 'PAID') toast.success('Payment received. Thank you.')
      else toast('No payment yet on Razorpay for this invoice.', { icon: 'ℹ️' })
      onDone()
    },
    onError: (e) => toast.error(errMsg(e, 'Could not check the payment')),
  })

  return (
    <div className="px-6 py-5">
      <div className="flex flex-wrap items-baseline justify-between gap-3">
        <div>
          <div className="text-sm text-gray-500">{inv.invoiceNo} · {inv.planLabel} plan</div>
          <div className="font-display text-[30px] leading-tight font-semibold text-gray-900 tabular-nums">{inr(inv.total)}</div>
        </div>
        <div className={`text-sm ${inv.overdue || purchase ? 'text-red-700 font-semibold' : 'text-gray-600'}`}>
          {purchase ? 'Pay now to start your plan'
            : inv.dueDate ? (inv.overdue ? `Overdue since ${fmtDate(inv.dueDate)}` : `Due by ${fmtDate(inv.dueDate)}`) : 'Payment due'}
        </div>
      </div>

      {inv.claimStatus === 'PENDING' && !editing && (
        <div className="mt-4 rounded-lg border border-sky-200 bg-sky-50 px-4 py-3 text-sm text-sky-900 flex gap-3">
          <Clock className="w-4 h-4 mt-0.5 flex-shrink-0" />
          <div className="flex-1">
            <div className="font-semibold">Payment reported, we are checking it</div>
            <div className="mt-0.5">
              {PAYMENT_METHOD_LABEL[inv.claimMethod as PaymentMethod]} · {inr(inv.claimAmount)}
              {inv.claimPaidOn && ` · paid ${fmtDate(inv.claimPaidOn)}`}{inv.claimRef && ` · ref ${inv.claimRef}`}
            </div>
            <div className="mt-1 text-sky-800/80">You will get an email once it is confirmed.</div>
          </div>
          <button onClick={() => setEditing(true)} className="text-sky-800 font-medium hover:underline self-start">Change</button>
        </div>
      )}
      {inv.claimStatus === 'REJECTED' && (
        <div className="mt-4 rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800 flex gap-3">
          <AlertCircle className="w-4 h-4 mt-0.5 flex-shrink-0" />
          <div>
            <div className="font-semibold">We could not confirm the payment you reported</div>
            <div className="mt-0.5">{inv.claimRejectReason}</div>
          </div>
        </div>
      )}

      {editing && (
        <>
          <div className="mt-4 flex flex-wrap gap-1 bg-gray-100 p-1 rounded-lg w-fit" role="tablist">
            {tabs.map(t => (
              <button key={t.key} role="tab" aria-selected={tab === t.key} onClick={() => setTab(t.key)}
                className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-sm font-medium ${tab === t.key ? 'bg-white shadow-sm text-gray-900' : 'text-gray-500 hover:text-gray-800'}`}>
                <t.icon className="w-4 h-4" /> {t.label}
              </button>
            ))}
          </div>

          <div className="mt-4">
            {tab === 'ONLINE' && (
              <div>
                <p className="text-sm text-gray-600 mb-3">UPI, debit or credit card, or net banking. The invoice is marked paid as soon as the payment goes through.</p>
                <div className="flex flex-wrap items-center gap-3">
                  <button onClick={() => onlineMut.mutate()} disabled={onlineMut.isPending} className="btn-primary">
                    {onlineMut.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <CreditCard className="w-4 h-4" />}
                    Pay {inr(inv.total)} with Razorpay
                  </button>
                  {inv.paymentLinkUrl && (
                    <button onClick={() => checkMut.mutate()} disabled={checkMut.isPending} className="btn-secondary">
                      {checkMut.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <RefreshCw className="w-4 h-4" />}
                      I've paid, check now
                    </button>
                  )}
                </div>
              </div>
            )}
            {tab === 'UPI' && <UpiPanel inv={inv} upiId={options.upiId} upiName={options.upiName} />}
            {tab === 'BANK_TRANSFER' && (
              <div className="rounded-lg border border-gray-200 bg-gray-50 px-4 py-3 text-sm text-gray-800 whitespace-pre-line">
                {options.bankDetails}
                <div className="mt-2 text-gray-500">Add <b className="text-gray-700">{inv.invoiceNo}</b> in the transfer remarks.</div>
              </div>
            )}
            {tab === 'CHEQUE' && (
              <div className="rounded-lg border border-gray-200 bg-gray-50 px-4 py-3 text-sm text-gray-800">
                Write the cheque in favour of <b>{options.chequePayee}</b> for {inr(inv.total)}, with {inv.invoiceNo} on the back.
                Hand it to the LabNexa team or courier it, then tell us the cheque number below.
              </div>
            )}
            {tab === 'CASH' && (
              <div className="rounded-lg border border-gray-200 bg-gray-50 px-4 py-3 text-sm text-gray-800">
                {options.cashNote || 'Pay cash to the LabNexa team and take a receipt.'} Then enter the receipt number below, if you have one.
              </div>
            )}

            {tab !== 'ONLINE' && (
              <ReportPaid inv={inv} method={tab as PaymentMethod} onDone={() => { setEditing(false); onDone() }}
                onCancel={inv.claimStatus === 'PENDING' ? () => setEditing(false) : undefined} />
            )}
          </div>
        </>
      )}
    </div>
  )
}

function UpiPanel({ inv, upiId, upiName }: { inv: PlanInvoice; upiId: string; upiName: string }) {
  const [qr, setQr] = useState<string | null>(null)
  const uri = `upi://pay?pa=${encodeURIComponent(upiId)}&pn=${encodeURIComponent(upiName)}`
    + `&am=${Number(inv.total).toFixed(2)}&cu=INR&tn=${encodeURIComponent(inv.invoiceNo)}`
  useEffect(() => {
    QRCode.toDataURL(uri, { width: 220, margin: 1, color: { dark: '#10212E', light: '#FFFFFF' } }).then(setQr).catch(() => setQr(null))
  }, [uri])
  const copy = () => navigator.clipboard?.writeText(upiId).then(() => toast.success('UPI ID copied'))
  return (
    <div className="flex flex-col sm:flex-row gap-5 items-start">
      <div className="rounded-xl border border-gray-200 bg-white p-3">
        {qr ? <img src={qr} alt={`UPI QR code to pay ${inr(inv.total)} to ${upiName}`} width={196} height={196} />
          : <div className="w-[196px] h-[196px] grid place-items-center text-gray-400"><Loader2 className="w-5 h-5 animate-spin" /></div>}
      </div>
      <div className="text-sm text-gray-700 space-y-2">
        <p>Scan with any UPI app (Google Pay, PhonePe, Paytm, BHIM). The amount {inr(inv.total)} and note {inv.invoiceNo} fill in by themselves.</p>
        <div className="flex items-center gap-2">
          <span className="text-gray-500">UPI ID</span>
          <code className="font-semibold text-gray-900">{upiId}</code>
          <button onClick={copy} className="text-primary-700 hover:text-primary-900" title="Copy UPI ID"><Copy className="w-4 h-4" /></button>
        </div>
        <a href={uri} className="inline-block text-primary-700 font-medium hover:underline sm:hidden">Open in UPI app</a>
        <p className="text-gray-500">After paying, enter the UTR (12-digit reference from your UPI app) below.</p>
      </div>
    </div>
  )
}

function ReportPaid({ inv, method, onDone, onCancel }: { inv: PlanInvoice; method: PaymentMethod; onDone: () => void; onCancel?: () => void }) {
  const [ref, setRef] = useState(inv.claimMethod === method ? inv.claimRef ?? '' : '')
  const [amount, setAmount] = useState(String(Number(inv.total)))
  const [paidOn, setPaidOn] = useState(today())
  const [note, setNote] = useState('')
  const [err, setErr] = useState<Record<string, string>>({})

  const refLabel = method === 'CHEQUE' ? 'Cheque number' : method === 'CASH' ? 'Receipt number' : 'UTR / transaction reference'
  const mut = useMutation({
    mutationFn: () => api.post(`/centers/my/invoices/${inv.id}/report-payment`, { method, reference: ref, amount, paidOn, note }),
    onSuccess: () => { toast.success('Thanks. We will confirm the payment and email you.'); onDone() },
    onError: (e) => toast.error(errMsg(e, 'Could not send the payment details')),
  })
  const submit = () => {
    const e: Record<string, string> = {}
    if (method !== 'CASH' && !ref.trim()) e.ref = `Enter the ${refLabel.toLowerCase()}`
    if (method === 'UPI' && ref.trim() && !/^[A-Za-z0-9]{8,30}$/.test(ref.trim())) e.ref = 'The UTR is usually 12 digits. Check it in your UPI app.'
    if (!(Number(amount) > 0)) e.amount = 'Enter the amount you paid'
    if (!paidOn) e.paidOn = 'Choose the date you paid'
    setErr(e)
    if (Object.keys(e).length) return
    mut.mutate()
  }
  const box = (k: string) => `input ${err[k] ? 'border-red-400 bg-red-50/40' : ''}`

  return (
    <div className="mt-5 pt-4 border-t border-dashed border-gray-200">
      <h3 className="text-sm font-semibold text-gray-900 flex items-center gap-1.5"><CheckCircle className="w-4 h-4 text-primary-600" /> I've paid</h3>
      <div className="mt-3 grid sm:grid-cols-3 gap-3">
        <label className="block">
          <span className="label">{refLabel}{method === 'CASH' && <span className="text-gray-400 font-normal"> (optional)</span>}</span>
          <input value={ref} onChange={e => setRef(e.target.value)} maxLength={120} className={box('ref')}
            placeholder={method === 'CHEQUE' ? '000231' : method === 'CASH' ? 'R-104' : '403211876543'} />
          {err.ref && <p className="text-xs text-red-600 mt-1">{err.ref}</p>}
        </label>
        <label className="block">
          <span className="label">Amount paid (₹)</span>
          <input value={amount} onChange={e => setAmount(e.target.value)} inputMode="decimal" className={box('amount')} />
          {err.amount && <p className="text-xs text-red-600 mt-1">{err.amount}</p>}
        </label>
        <label className="block">
          <span className="label">Paid on</span>
          <input type="date" value={paidOn} max={today()} onChange={e => setPaidOn(e.target.value)} className={box('paidOn')} />
          {err.paidOn && <p className="text-xs text-red-600 mt-1">{err.paidOn}</p>}
        </label>
      </div>
      <label className="block mt-3">
        <span className="label">Note <span className="text-gray-400 font-normal">(optional)</span></span>
        <input value={note} onChange={e => setNote(e.target.value)} maxLength={300} className="input" placeholder="e.g. Paid from HDFC current account" />
      </label>
      <div className="mt-4 flex gap-2">
        <button onClick={submit} disabled={mut.isPending} className="btn-primary">
          {mut.isPending && <Loader2 className="w-4 h-4 animate-spin" />} Send payment details
        </button>
        {onCancel && <button onClick={onCancel} className="btn-secondary">Cancel</button>}
      </div>
    </div>
  )
}
