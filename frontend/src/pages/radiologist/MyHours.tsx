import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Loader2 } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'
import { useAuthStore } from '../../store/authStore'
import { SignatureEditor } from '../../components/common/Signature'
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
          <h1 className="page-title">My Profile</h1>
          <p className="text-sm text-gray-500 mt-1">
            Your reporting hours and the signature printed on your reports.
          </p>
        </div>
      </div>
      <div className="card p-6">
        <h2 className="text-base font-semibold text-gray-900 mb-4">Reporting hours</h2>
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
      <div className="card p-6 mt-6">
        <h2 className="text-base font-semibold text-gray-900 mb-4">My signature</h2>
        {userId && <SignatureEditor userId={userId} />}
      </div>
    </div>
  )
}
