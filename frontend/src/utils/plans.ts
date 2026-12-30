import { useQuery } from '@tanstack/react-query'
import api from '../services/api'
import type { SubscriptionPlan } from '../types'

export interface PlanRow { plan: SubscriptionPlan; centers: number }

/** Super admin: every plan with how many centres use it. */
export function useAdminPlans() {
  return useQuery<PlanRow[]>({
    queryKey: ['admin-plans'],
    queryFn: () => api.get('/admin/plans').then(r => r.data),
    staleTime: 60 * 1000,
  })
}

/** STARTER -> Starter, GOLD_2027 -> Gold 2027 (when the plan list is not at hand). */
export function prettyPlan(code: string | null | undefined) {
  if (!code) return '—'
  return code.charAt(0) + code.slice(1).toLowerCase().replace(/_/g, ' ')
}

/** Label lookup from the super admin's plan list, with a readable fallback. */
export function usePlanLabel() {
  const { data } = useAdminPlans()
  return (code: string | null | undefined) => data?.find(r => r.plan.code === code)?.plan.label ?? prettyPlan(code)
}
