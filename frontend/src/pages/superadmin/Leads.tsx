import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Inbox, Phone, Mail, FlaskConical } from 'lucide-react'
import { DemoAccountModal, type DemoPrefill } from './DemoAccount'
import toast from 'react-hot-toast'
import api from '../../services/api'
import { fmtDateTime } from '../../utils/date'

type LeadStatus = 'NEW' | 'CONTACTED' | 'CLOSED'

interface Lead {
  id: number
  name: string
  centerName: string
  city: string | null
  phone: string
  email: string | null
  casesPerMonth: string
  branches: string | null
  modalities: string | null
  needsViewer: string | null
  message: string | null
  product: string | null
  source: string | null
  status: LeadStatus
  adminNote: string | null
  createdAt: string
}

const statusStyle: Record<LeadStatus, string> = {
  NEW: 'bg-primary-100 text-primary-700',
  CONTACTED: 'bg-amber-100 text-amber-700',
  CLOSED: 'bg-gray-100 text-gray-600',
}

const viewerLabel: Record<string, string> = { YES: 'Needs viewer', NO: 'Report only', NOT_SURE: 'Viewer: not sure' }

export default function Leads() {
  const [demoFor, setDemoFor] = useState<DemoPrefill | null>(null)
  const qc = useQueryClient()
  const [filter, setFilter] = useState<LeadStatus | ''>('NEW')

  const { data = [], isLoading } = useQuery<Lead[]>({
    queryKey: ['leads', filter],
    queryFn: () => api.get('/admin/leads', { params: filter ? { status: filter } : {} }).then(r => r.data),
  })

  const update = useMutation({
    mutationFn: ({ id, body }: { id: number; body: Partial<Pick<Lead, 'status' | 'adminNote'>> }) =>
      api.patch(`/admin/leads/${id}`, body),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['leads'] }); toast.success('Saved') },
    onError: () => toast.error('Could not save'),
  })

  return (
    <div>
      <div className="page-header">
        <div className="flex items-center gap-3">
          <Inbox className="w-6 h-6 text-primary-600" />
          <div>
            <h1 className="page-title">Quote Requests</h1>
            <p className="text-sm text-gray-500">Sent from the home page contact form</p>
          </div>
        </div>
        <select value={filter} onChange={e => setFilter(e.target.value as LeadStatus | '')} className="input w-40">
          <option value="NEW">New</option>
          <option value="CONTACTED">Contacted</option>
          <option value="CLOSED">Closed</option>
          <option value="">All</option>
        </select>
      </div>

      {isLoading ? (
        <div className="card p-10 text-center text-gray-400">Loading…</div>
      ) : data.length === 0 ? (
        <div className="card p-10 text-center text-gray-500">No requests here yet.</div>
      ) : (
        <div className="space-y-3">
          {data.map(l => (
            <div key={l.id} className="card p-5">
              <div className="flex flex-wrap items-start justify-between gap-4">
                <div className="min-w-0">
                  <div className="flex items-center gap-2 flex-wrap">
                    <h3 className="font-semibold text-gray-900">{l.centerName}</h3>
                    {l.city && <span className="text-sm text-gray-500">{l.city}</span>}
                    <span className={`text-xs font-semibold px-2 py-0.5 rounded-full ${statusStyle[l.status]}`}>{l.status}</span>
                  </div>
                  <div className="mt-1 text-sm text-gray-700">{l.name}</div>
                  <div className="mt-1 flex flex-wrap gap-4 text-sm">
                    <a href={`tel:${l.phone}`} className="inline-flex items-center gap-1 text-primary-700 hover:underline">
                      <Phone className="w-3.5 h-3.5" /> {l.phone}
                    </a>
                    {l.email && (
                      <a href={`mailto:${l.email}`} className="inline-flex items-center gap-1 text-primary-700 hover:underline">
                        <Mail className="w-3.5 h-3.5" /> {l.email}
                      </a>
                    )}
                  </div>
                </div>
                <div className="text-xs text-gray-400">{fmtDateTime(l.createdAt)}</div>
              </div>

              <div className="mt-3 flex flex-wrap gap-2 text-xs">
                <span className="px-2 py-1 rounded bg-gray-900 text-white font-medium">
                  {l.product === 'BOTH' ? 'RIS + LIMS' : (l.product ?? 'RIS')}
                </span>
                {l.source && <span className="px-2 py-1 rounded bg-gray-100 text-gray-500">from {l.source}</span>}
                <span className="px-2 py-1 rounded bg-gray-100 text-gray-700">Cases/month: {l.casesPerMonth}</span>
                {l.branches && <span className="px-2 py-1 rounded bg-gray-100 text-gray-700">Branches: {l.branches}</span>}
                {l.needsViewer && <span className="px-2 py-1 rounded bg-gray-100 text-gray-700">{viewerLabel[l.needsViewer] ?? l.needsViewer}</span>}
                {l.modalities?.split(',').map(m => (
                  <span key={m} className="px-2 py-1 rounded bg-primary-50 text-primary-700">{m}</span>
                ))}
              </div>
              {l.message && <p className="mt-3 text-sm text-gray-600 whitespace-pre-wrap">{l.message}</p>}

              <div className="mt-4 flex flex-wrap items-center gap-3 border-t pt-3">
                <select value={l.status} onChange={e => update.mutate({ id: l.id, body: { status: e.target.value as LeadStatus } })}
                  className="input w-40 text-sm py-1.5">
                  <option value="NEW">New</option>
                  <option value="CONTACTED">Contacted</option>
                  <option value="CLOSED">Closed</option>
                </select>
                <button onClick={() => setDemoFor({ centerName: l.centerName, contactPerson: l.name, email: l.email ?? '', mobile: l.phone, city: l.city ?? '', leadId: l.id })}
                  className="btn-secondary text-sm py-1.5"><FlaskConical className="w-4 h-4" /> Create demo</button>
                <input defaultValue={l.adminNote ?? ''} placeholder="Note (press Enter to save)" maxLength={1000}
                  onKeyDown={e => { if (e.key === 'Enter') update.mutate({ id: l.id, body: { adminNote: (e.target as HTMLInputElement).value } }) }}
                  className="input flex-1 min-w-[200px] text-sm py-1.5" />
              </div>
            </div>
          ))}
        </div>
      )}
      <DemoAccountModal open={!!demoFor} onClose={() => setDemoFor(null)} prefill={demoFor ?? undefined} />
    </div>
  )
}
