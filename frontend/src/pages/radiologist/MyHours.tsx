import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Loader2 } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'
import { useAuthStore } from '../../store/authStore'
import AvailabilityEditor, { AvailabilitySlot, describeSlots, hasInvalidSlot } from '../../components/common/AvailabilityEditor'

/** A radiologist sets the hours when they take cases. */
export default function MyHours() {
  const userId = useAuthStore(s => s.user?.userId)
  const qc = useQueryClient()
  const [slots, setSlots] = useState<AvailabilitySlot[] | null>(null)
  const { data, isLoading } = useQuery<AvailabilitySlot[]>({
    queryKey: ['availability', userId],
    queryFn: () => api.get(`/radiologists/${userId}/availability`).then(r => r.data),
    enabled: !!userId,
  })
  const save = useMutation({
    mutationFn: () => api.put(`/radiologists/${userId}/availability`, slots ?? data ?? []),
    onSuccess: () => { toast.success('Reporting hours saved'); qc.invalidateQueries({ queryKey: ['availability'] }); setSlots(null) },
    onError: (e: { response?: { data?: { message?: string } } }) =>
      toast.error(e?.response?.data?.message ?? 'Could not save the hours'),
  })
  const current = slots ?? data ?? []

  return (
    <div className="max-w-3xl">
      <div className="page-header">
        <div>
          <h1 className="page-title">My Hours</h1>
          <p className="text-sm text-gray-500 mt-1">
            When you take cases. The centre sees who is available when assigning studies.
          </p>
        </div>
      </div>
      <div className="card p-6">
        {isLoading || !data ? (
          <div className="py-10 text-center text-gray-400">Loading…</div>
        ) : (
          <>
            <p className="text-sm text-gray-700 mb-5">Now set: <span className="font-semibold">{describeSlots(data)}</span></p>
            <AvailabilityEditor value={data} onChange={setSlots} />
            <div className="mt-6 flex justify-end">
              <button onClick={() => save.mutate()} disabled={save.isPending || hasInvalidSlot(current)} className="btn-primary">
                {save.isPending && <Loader2 className="w-4 h-4 animate-spin" />} Save hours
              </button>
            </div>
          </>
        )}
      </div>
    </div>
  )
}
