import { useQuery } from '@tanstack/react-query'
import { Building2 } from 'lucide-react'
import api from '../../services/api'
import { useAuthStore } from '../../store/authStore'
import { useBranchStore } from '../../store/branchStore'
import type { Branch } from '../../types'

/** Header branch filter for users who can see every branch. Hidden when the center has one branch. */
export default function BranchSelector() {
  const user = useAuthStore(s => s.user)
  const { selectedBranchId, setSelectedBranchId } = useBranchStore()
  const canChoose = !user?.branchId && (user?.role === 'CENTER_ADMIN' || user?.role === 'REPORT_APPROVER')
  const { data: branches = [] } = useQuery<Branch[]>({
    queryKey: ['branches'],
    queryFn: () => api.get('/branches').then(r => r.data),
    enabled: canChoose,
    staleTime: 60_000,
  })

  if (user?.branchId) {
    return (
      <div className="flex items-center gap-2 text-xs text-primary-200 px-3">
        <Building2 className="w-3.5 h-3.5" /> {user.branchName ?? 'My branch'}
      </div>
    )
  }
  if (!canChoose || branches.length < 2) return null

  return (
    <div className="px-3">
      <label className="block text-[10px] uppercase tracking-wide text-primary-300 mb-1">Branch</label>
      <select value={selectedBranchId ?? ''}
        onChange={e => setSelectedBranchId(e.target.value ? Number(e.target.value) : null)}
        className="w-full bg-primary-800 border border-primary-700 text-white text-sm rounded-lg px-2 py-1.5">
        <option value="">All branches</option>
        {branches.map(b => (
          <option key={b.id} value={b.id}>{b.name}{b.active ? '' : ' (off)'}</option>
        ))}
      </select>
    </div>
  )
}
