import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Loader2 } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'
import Modal from './Modal'
import AvailabilityEditor, { AvailabilitySlot, hasInvalidSlot } from './AvailabilityEditor'

/** Edit a radiologist's weekly reporting hours (center admin, or the radiologist themselves). */
export default function HoursModal({ userId, name, onClose }: { userId: number; name: string; onClose: () => void }) {
  const qc = useQueryClient()
  const [slots, setSlots] = useState<AvailabilitySlot[] | null>(null)
  const { data, isLoading } = useQuery<AvailabilitySlot[]>({
    queryKey: ['availability', userId],
    queryFn: () => api.get(`/radiologists/${userId}/availability`).then(r => r.data),
  })
  const save = useMutation({
    mutationFn: () => api.put(`/radiologists/${userId}/availability`, slots ?? data ?? []),
    onSuccess: () => {
      toast.success('Reporting hours saved')
      ;['availability', 'doctors'].forEach(k => qc.invalidateQueries({ queryKey: [k] }))
      onClose()
    },
    onError: (e: { response?: { data?: { message?: string } } }) =>
      toast.error(e?.response?.data?.message ?? 'Could not save the hours'),
  })
  const current = slots ?? data ?? []
  return (
    <Modal open onClose={onClose} title={`Reporting hours: ${name}`} size="lg">
      {isLoading || !data ? (
        <div className="py-10 text-center text-gray-400">Loading…</div>
      ) : (
        <div className="space-y-5">
          <AvailabilityEditor value={data} onChange={setSlots} />
          <div className="flex justify-end gap-2 pt-2 border-t border-gray-100">
            <button onClick={onClose} className="btn-secondary">Cancel</button>
            <button onClick={() => save.mutate()} disabled={save.isPending || hasInvalidSlot(current)} className="btn-primary">
              {save.isPending && <Loader2 className="w-4 h-4 animate-spin" />} Save hours
            </button>
          </div>
        </div>
      )}
    </Modal>
  )
}
