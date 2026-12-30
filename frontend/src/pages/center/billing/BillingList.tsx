import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { Plus, CreditCard, Printer } from 'lucide-react'
import api from '../../../services/api'
import { BillingRecord, PageResponse } from '../../../types'
import StatusBadge from '../../../components/common/StatusBadge'
import { fmtDateTime } from '../../../utils/date'
import { useBranchFilter } from '../../../store/branchStore'

export default function BillingList() {
  const [page, setPage] = useState(0)
  const branchId = useBranchFilter()
  const { data, isLoading } = useQuery<PageResponse<BillingRecord>>({
    queryKey: ['billing-list', page, branchId],
    queryFn: () => api.get('/billing', { params: { page, size: 50, branchId } }).then(r => r.data),
  })

  const bills = data?.content ?? []

  return (
    <div>
      <div className="page-header">
        <h1 className="page-title">Billing</h1>
        <Link to="/center/billing/new" className="btn-primary">
          <Plus className="w-4 h-4" /> New Invoice
        </Link>
      </div>

      <div className="card">
        <div className="table-container">
          <table className="table">
            <thead>
              <tr>
                {['Lab No', 'Patient', 'Study', 'Invoice No', 'Amount', 'Status', 'Date', 'Actions'].map(h => (
                  <th key={h} className="th">{h}</th>
                ))}
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-50">
              {isLoading ? (
                Array.from({ length: 5 }).map((_, i) => (
                  <tr key={i}><td colSpan={8}><div className="td animate-pulse h-4 bg-gray-100 rounded" /></td></tr>
                ))
              ) : bills.length === 0 ? (
                <tr><td colSpan={8} className="td text-center py-10 text-gray-400">
                  <CreditCard className="w-8 h-8 mx-auto mb-2 opacity-40" />
                  No billing records found
                </td></tr>
              ) : bills.map(b => (
                <tr key={b.id} className="hover:bg-gray-50 transition-colors">
                  <td className="td font-mono text-xs">
                    {b.labNo}
                    {b.branchName && <div className="font-sans text-gray-400 mt-0.5">{b.branchName}</div>}
                  </td>
                  <td className="td font-medium">{b.patientName}</td>
                  <td className="td text-gray-600">{b.studyDescription ?? b.testName}</td>
                  <td className="td font-mono text-xs">{b.invoiceNo}</td>
                  <td className="td">
                    <div className="font-semibold">₹{b.netAmount}</div>
                    {b.discount > 0 && (
                      <div className="text-xs text-gray-400">Disc: ₹{b.discount}</div>
                    )}
                    {b.paymentMode && <div className="text-xs text-gray-400">{b.paymentMode}</div>}
                  </td>
                  <td className="td"><StatusBadge status={b.paymentStatus} /></td>
                  <td className="td text-gray-500 text-xs">{fmtDateTime(b.createdAt)}</td>
                  <td className="td">
                    <Link to={`/center/billing/${b.studyId}/print`}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-primary-600 hover:bg-primary-700 text-white text-xs font-medium rounded-lg transition-colors">
                      <Printer className="w-3 h-3" /> Print Bill
                    </Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {data && data.totalPages > 1 && (
          <div className="flex items-center justify-between px-4 py-3 border-t border-gray-100 text-sm">
            <span className="text-gray-500">Page {data.number + 1} of {data.totalPages} · {data.totalElements} bills</span>
            <div className="flex gap-2">
              <button className="btn-secondary" disabled={page === 0} onClick={() => setPage(p => p - 1)}>Previous</button>
              <button className="btn-secondary" disabled={page + 1 >= data.totalPages} onClick={() => setPage(p => p + 1)}>Next</button>
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
