import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { AlertTriangle, Clock } from 'lucide-react'
import api from '../../services/api'
import { useAuthStore } from '../../store/authStore'
import type { PlanInfo } from '../../types'

/** Warns center users when the plan has expired, ends soon, or the monthly limit is near. */
export default function PlanBanner() {
  const { user } = useAuthStore()
  const { data } = useQuery<PlanInfo>({
    queryKey: ['my-plan'],
    queryFn: () => api.get('/centers/my/plan').then(r => r.data),
    staleTime: 5 * 60 * 1000,
    retry: false,
  })
  if (!data) return null

  const isAdmin = user?.role === 'CENTER_ADMIN'
  const action = isAdmin
    ? <Link to="/center/plan" className="font-semibold underline whitespace-nowrap">View plans</Link>
    : <span className="whitespace-nowrap">Please contact your center admin.</span>

  let tone: 'red' | 'amber' | null = null
  let text = ''
  if (data.access === 'EXPIRED') {
    tone = 'red'
    text = 'Your plan has expired. New studies are paused until the plan is renewed or upgraded.'
  } else if (data.limitReached && Number(data.extraStudyPrice) > 0) {
    tone = 'amber'
    text = `Monthly limit of ${data.maxStudiesPerMonth} studies reached. Extra studies are charged ₹${Number(data.extraStudyPrice).toLocaleString('en-IN')} each`
      + (data.extraStudiesThisMonth > 0
        ? ` (${data.extraStudiesThisMonth} so far, ₹${Number(data.extraChargesThisMonth).toLocaleString('en-IN')}).`
        : '.')
  } else if (data.limitReached) {
    tone = 'red'
    text = `Monthly study limit reached (${data.studiesThisMonth}/${data.maxStudiesPerMonth}). New studies are paused until next month or a plan upgrade.`
  } else if (data.daysLeft !== null && data.daysLeft <= 7) {
    tone = 'amber'
    text = data.daysLeft <= 0
      ? 'Your plan ends today.'
      : `Your plan ends in ${data.daysLeft} day${data.daysLeft === 1 ? '' : 's'}.`
  } else if (data.maxStudiesPerMonth > 0 && data.studiesThisMonth >= data.maxStudiesPerMonth * 0.9) {
    tone = 'amber'
    text = `You have used ${data.studiesThisMonth} of ${data.maxStudiesPerMonth} studies this month.`
  }
  if (!tone) return null

  const Icon = tone === 'red' ? AlertTriangle : Clock
  return (
    <div className={tone === 'red'
      ? 'bg-red-50 border-b border-red-200 text-red-800'
      : 'bg-amber-50 border-b border-amber-200 text-amber-800'}>
      <div className="px-6 py-2.5 flex items-center gap-3 text-sm">
        <Icon className="w-4 h-4 flex-shrink-0" />
        <span className="flex-1">{text}</span>
        {data.pendingRequest
          ? <span className="whitespace-nowrap">Plan change request pending.</span>
          : action}
      </div>
    </div>
  )
}
