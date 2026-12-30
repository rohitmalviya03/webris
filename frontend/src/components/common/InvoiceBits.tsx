import api from '../../services/api'
import type { PlanInvoice } from '../../types'

export const inr = (v: number | null | undefined) => {
  const n = Number(v ?? 0)
  return `₹${n.toLocaleString('en-IN', Number.isInteger(n) ? {} : { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

export const fmtDate = (d: string | null | undefined) =>
  d ? new Date(d).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' }) : '—'

export function InvoiceStatus({ status, overdue, claim }: { status: PlanInvoice['status']; overdue?: boolean; claim?: PlanInvoice['claimStatus'] }) {
  const checking = status === 'UNPAID' && claim === 'PENDING'
  const cls = status === 'PAID' ? 'bg-green-100 text-green-700'
    : status === 'CANCELLED' ? 'bg-gray-100 text-gray-500'
    : checking ? 'bg-sky-100 text-sky-700'
    : overdue ? 'bg-red-100 text-red-700' : 'bg-amber-100 text-amber-700'
  const label = status === 'PAID' ? 'Paid' : status === 'CANCELLED' ? 'Cancelled'
    : checking ? 'Payment being checked' : overdue ? 'Overdue' : 'Payment due'
  return <span className={`text-xs font-semibold px-2 py-0.5 rounded-full ${cls}`}>{label}</span>
}

/** Download an invoice PDF through the signed-in API. */
export async function downloadInvoice(url: string, invoiceNo: string) {
  const res = await api.get(url, { responseType: 'blob' })
  const href = URL.createObjectURL(new Blob([res.data], { type: 'application/pdf' }))
  const a = document.createElement('a')
  a.href = href
  a.download = `${invoiceNo}.pdf`
  a.click()
  URL.revokeObjectURL(href)
}
