import { useEffect, useRef, useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Loader2, Upload, Trash2 } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../services/api'

/**
 * Loads a radiologist's signature image through the signed-in API (it is never public)
 * and returns a local object URL for <img>. Null when there is none.
 */
export function useSignatureUrl(userId: number | null | undefined, enabled = true) {
  const { data } = useQuery<Blob | null>({
    queryKey: ['signature', userId],
    queryFn: () => api.get(`/radiologists/${userId}/signature`, { responseType: 'blob' })
      .then(r => r.data as Blob).catch(() => null),
    enabled: !!userId && enabled,
    staleTime: 5 * 60 * 1000,
  })
  const [url, setUrl] = useState<string | null>(null)
  useEffect(() => {
    if (!data) { setUrl(null); return }
    const u = URL.createObjectURL(data)
    setUrl(u)
    return () => URL.revokeObjectURL(u)
  }, [data])
  return url
}

function errMsg(e: unknown, fallback: string) {
  return (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? fallback
}

/** Upload, see and remove a radiologist's signature. */
export function SignatureEditor({ userId }: { userId: number }) {
  const qc = useQueryClient()
  const fileRef = useRef<HTMLInputElement>(null)
  const url = useSignatureUrl(userId)
  const refresh = () => qc.invalidateQueries({ queryKey: ['signature', userId] })

  const upload = useMutation({
    mutationFn: (file: File) => {
      const fd = new FormData(); fd.append('file', file)
      return api.post(`/radiologists/${userId}/signature`, fd, { headers: { 'Content-Type': 'multipart/form-data' } })
    },
    onSuccess: () => { refresh(); toast.success('Signature saved') },
    onError: (e) => toast.error(errMsg(e, 'Could not upload the signature')),
  })
  const remove = useMutation({
    mutationFn: () => api.delete(`/radiologists/${userId}/signature`),
    onSuccess: () => { refresh(); toast.success('Signature removed') },
    onError: (e) => toast.error(errMsg(e, 'Could not remove the signature')),
  })

  return (
    <div className="space-y-4">
      <div className="h-28 rounded-lg border border-dashed border-gray-300 bg-white flex items-center justify-center">
        {url ? <img src={url} alt="Signature" className="max-h-24 max-w-[80%] object-contain" />
          : <span className="text-sm text-gray-400">No signature uploaded</span>}
      </div>
      <div className="flex flex-wrap items-center gap-2">
        <input ref={fileRef} type="file" accept="image/png,image/jpeg" className="hidden"
          onChange={e => { const f = e.target.files?.[0]; if (f) upload.mutate(f); e.target.value = '' }} />
        <button type="button" onClick={() => fileRef.current?.click()} disabled={upload.isPending} className="btn-secondary">
          {upload.isPending ? <Loader2 className="w-4 h-4 animate-spin" /> : <Upload className="w-4 h-4" />}
          {url ? 'Change signature' : 'Upload signature'}
        </button>
        {url && (
          <button type="button" onClick={() => remove.mutate()} disabled={remove.isPending} className="btn-secondary text-red-600">
            <Trash2 className="w-4 h-4" /> Remove
          </button>
        )}
      </div>
      <p className="text-xs text-gray-500 leading-relaxed">
        Sign in dark ink on white paper, take a clear photo or scan, and crop close to the signature.
        PNG or JPG under 300 KB. It prints only on final reports, above the radiologist's name.
      </p>
    </div>
  )
}
