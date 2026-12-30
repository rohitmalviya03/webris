import { useEffect } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { Lock, Receipt, Clock } from 'lucide-react'
import api from '../../services/api'
import { useAuthStore } from '../../store/authStore'
import type { CenterPaymentStatus } from '../../types'
import { fmtDate, inr } from './InvoiceBits'

export function usePaymentStatus() {
  const qc = useQueryClient()
  useEffect(() => {
    const refresh = () => qc.invalidateQueries({ queryKey: ['payment-status'] })
    window.addEventListener('payment-due', refresh)
    return () => window.removeEventListener('payment-due', refresh)
  }, [qc])
  return useQuery<CenterPaymentStatus>({
    queryKey: ['payment-status'],
    queryFn: () => api.get('/centers/my/payment-status').then(r => r.data),
    staleTime: 60 * 1000,
    refetchInterval: 5 * 60 * 1000,
    retry: false,
  })
}

/** Top-of-page notice: work paused for an overdue invoice, a payment due soon, or a payment being checked. */
export default function PaymentBanner() {
  const { user } = useAuthStore()
  const { data } = usePaymentStatus()
  if (!data) return null
  const isAdmin = user?.role === 'CENTER_ADMIN'
  const action = isAdmin
    ? <Link to="/center/plan" className="font-semibold underline whitespace-nowrap">Pay now</Link>
    : <span className="whitespace-nowrap">Please ask your centre admin to pay it.</span>

  if (data.locked) {
    return (
      <div className="bg-red-50 border-b border-red-200 text-red-800">
        <div className="px-6 py-2.5 flex items-center gap-3 text-sm">
          <Lock className="w-4 h-4 flex-shrink-0" />
          <span className="flex-1">
            Invoice {data.blockingInvoiceNo} ({inr(data.blockingAmount)}) {data.blockingDueDate && new Date(data.blockingDueDate) < new Date(new Date().toDateString())
              ? `was due on ${fmtDate(data.blockingDueDate)}` : 'is not paid yet'}.
            New patients, studies and reports are paused until it is paid. You can still view and print past work.
          </span>
          {action}
        </div>
      </div>
    )
  }

  const unpaid = data.unpaid ?? []
  const checking = unpaid.find(i => i.claimStatus === 'PENDING')
  if (checking && isAdmin) {
    return (
      <div className="bg-sky-50 border-b border-sky-200 text-sky-800">
        <div className="px-6 py-2.5 flex items-center gap-3 text-sm">
          <Clock className="w-4 h-4 flex-shrink-0" />
          <span className="flex-1">We are checking your payment for invoice {checking.invoiceNo}. You will get an email once it is confirmed.</span>
        </div>
      </div>
    )
  }
  const next = unpaid.find(i => i.claimStatus !== 'PENDING')
  if (!next || !isAdmin) return null
  return (
    <div className="bg-amber-50 border-b border-amber-200 text-amber-800">
      <div className="px-6 py-2.5 flex items-center gap-3 text-sm">
        <Receipt className="w-4 h-4 flex-shrink-0" />
        <span className="flex-1">
          Invoice {next.invoiceNo} of {inr(next.total)} is due{next.dueDate ? ` by ${fmtDate(next.dueDate)}` : ''}.
          {data.lockEnabled !== false && ' Pay before then to keep adding studies and reports.'}
        </span>
        {action}
      </div>
    </div>
  )
}
