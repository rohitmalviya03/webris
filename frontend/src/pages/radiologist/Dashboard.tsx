import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { Monitor, Clock, CheckCircle, Activity, Eye, FileText, Building2 } from 'lucide-react'
import api from '../../services/api'
import { Study } from '../../types'
import StatusBadge from '../../components/common/StatusBadge'
import { fmtDateTime } from '../../utils/date'
import { useAuthStore } from '../../store/authStore'

interface DoctorStats {
  pending: number
  drafts: number
  assignedToday: number
  reportedToday: number
  reportedThisWeek: number
  reportedThisMonth: number
  reportedAllTime: number
  avgTurnaroundHoursThisMonth: number | null
  oldestPendingAssignedAt: string | null
  hasSchedule: boolean
  availableNow: boolean
  todayHours: string | null
  nextAvailable: string | null
  recent: { studyId: number; labNo: string; patientName: string | null; studyDescription: string | null
            modality: string | null; finalisedAt: string; turnaroundHours: number | null }[]
}

function Stat({ label, value, note }: { label: string; value: React.ReactNode; note?: React.ReactNode }) {
  return (
    <div className="card p-5">
      <p className="text-sm text-gray-500">{label}</p>
      <p className="mt-2 font-display text-[30px] leading-none font-semibold tracking-tight text-gray-900 tabular-nums">{value}</p>
      {note && <p className="mt-2 text-xs text-gray-500">{note}</p>}
    </div>
  )
}

export default function DoctorDashboard() {
  const user = useAuthStore(s => s.user)

  const { data: cases = [], isLoading } = useQuery<Study[]>({
    queryKey: ['my-cases'],
    queryFn: () => api.get('/assignments/my-cases').then(r => r.data),
    refetchInterval: 30000,
  })

  const { data: stats } = useQuery<DoctorStats>({
    queryKey: ['my-stats'],
    queryFn: () => api.get('/assignments/my-stats').then(r => r.data),
    refetchInterval: 30000,
  })

  const pending = cases.filter(c => ['ASSIGNED', 'REPORT_PENDING'].includes(c.status))
  const recent = stats?.recent ?? []
  const hrs = (h: number | null | undefined) => h == null ? '—' : h < 1 ? `${Math.round(h * 60)} min` : `${h} h`

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-title">My Cases</h1>
          <div className="flex items-center gap-3 mt-1">
            <p className="text-gray-500 text-sm">Welcome, {user?.fullName}</p>
            {user?.centerName && (
              <span className="inline-flex items-center gap-1 text-xs font-medium text-primary-700 bg-primary-50 border border-primary-100 rounded-full px-2.5 py-0.5">
                <Building2 className="w-3 h-3" />
                {user.centerName}
              </span>
            )}
          </div>
        </div>
        <div className="flex items-center gap-3">
          <Link to="/doctor/reports" className="btn-secondary text-sm">
            <FileText className="w-4 h-4" /> My Reports
          </Link>
          <span className="flex items-center gap-1.5 text-sm text-gray-400">
            <Activity className="w-4 h-4" />
            {new Date().toLocaleDateString('en-IN', { weekday: 'long', year: 'numeric', month: 'long', day: 'numeric' })}
          </span>
        </div>
      </div>

      {/* Hours */}
      {stats && (
        <div className={`mb-4 flex flex-wrap items-center gap-x-3 gap-y-1 rounded-xl border px-4 py-3 text-sm ${
          stats.availableNow ? 'border-green-200 bg-green-50 text-green-800' : 'border-gray-200 bg-white text-gray-600'}`}>
          <span className={`w-2 h-2 rounded-full ${stats.availableNow ? 'bg-green-500' : 'bg-gray-400'}`} />
          <span className="font-medium">
            {!stats.hasSchedule ? 'Reporting hours not set'
              : stats.availableNow ? 'You are available now' : 'You are off now'}
          </span>
          {stats.hasSchedule && (
            <span>{stats.todayHours ? `Today ${stats.todayHours}` : 'No hours today'}
              {!stats.availableNow && stats.nextAvailable ? `, next ${stats.nextAvailable}` : ''}</span>
          )}
          <Link to="/doctor/hours" className="ml-auto text-primary-700 hover:underline">
            {stats.hasSchedule ? 'Change hours' : 'Set your hours'}
          </Link>
        </div>
      )}

      {/* Summary */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4 mb-6">
        <Stat label="Pending cases" value={stats?.pending ?? pending.length}
          note={stats ? <>{stats.drafts} with a saved draft{stats.oldestPendingAssignedAt ? <>, oldest from {fmtDateTime(stats.oldestPendingAssignedAt)}</> : null}</> : null} />
        <Stat label="Reported today" value={stats?.reportedToday ?? '—'}
          note={stats ? `${stats.assignedToday} assigned today` : null} />
        <Stat label="Reported this month" value={stats?.reportedThisMonth ?? '—'}
          note={stats ? `${stats.reportedThisWeek} this week, ${stats.reportedAllTime.toLocaleString('en-IN')} in all` : null} />
        <Stat label="Average turnaround" value={hrs(stats?.avgTurnaroundHoursThisMonth)}
          note="From assignment to final report, this month" />
      </div>

      {/* Pending Cases */}
      <div className="card mb-6">
        <div className="px-6 py-4 border-b flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Clock className="w-4 h-4 text-orange-500" />
            <h2 className="font-semibold text-gray-800">Pending Cases</h2>
            {pending.length > 0 && (
              <span className="text-xs bg-orange-100 text-orange-700 px-2 py-0.5 rounded-full font-medium">
                {pending.length}
              </span>
            )}
          </div>
          <span className="text-xs text-gray-400">Auto-refreshes every 30s</span>
        </div>
        <div className="table-container">
          <table className="table">
            <thead>
              <tr>
                {['Lab No', 'Patient', 'Study / Modality', 'Clinical History', 'Status', 'Assigned', 'Action'].map(h => (
                  <th key={h} className="th">{h}</th>
                ))}
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-50">
              {isLoading ? (
                Array.from({ length: 3 }).map((_, i) => (
                  <tr key={i}><td colSpan={7}><div className="td animate-pulse h-4 bg-gray-100 rounded" /></td></tr>
                ))
              ) : pending.length === 0 ? (
                <tr><td colSpan={7} className="td text-center py-10 text-gray-400">
                  <CheckCircle className="w-8 h-8 mx-auto mb-2 text-green-300" />
                  <p>All caught up — no pending cases</p>
                </td></tr>
              ) : pending.map(c => (
                <tr key={c.id} className="hover:bg-gray-50 transition-colors">
                  <td className="td">
                    <span className="font-mono text-xs bg-primary-50 text-primary-700 px-2 py-0.5 rounded">{c.labNo}</span>
                  </td>
                  <td className="td">
                    <div className="font-medium">{c.patientName}</div>
                    <div className="text-xs text-gray-400">{c.patientCode}</div>
                  </td>
                  <td className="td">
                    <div>{c.studyDescription}</div>
                    <span className="text-xs bg-gray-100 text-gray-600 px-1.5 py-0.5 rounded">{c.modality}</span>
                  </td>
                  <td className="td text-gray-500 max-w-xs">
                    <p className="truncate text-xs">{c.clinicalHistory ?? '—'}</p>
                  </td>
                  <td className="td"><StatusBadge status={c.status} /></td>
                  <td className="td text-gray-500 text-xs">{fmtDateTime(c.assignedAt)}</td>
                  <td className="td">
                    <Link to={`/doctor/workstation/${c.id}`}
                      className="btn-primary text-xs py-1.5 px-3">
                      <Monitor className="w-3 h-3" /> Open
                    </Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* Recently reported */}
      <div className="card">
        <div className="px-6 py-4 border-b flex items-center justify-between">
          <div className="flex items-center gap-2">
            <CheckCircle className="w-4 h-4 text-green-600" />
            <h2 className="font-semibold text-gray-900">Recently reported</h2>
          </div>
          <Link to="/doctor/reports" className="text-xs text-primary-700 hover:underline flex items-center gap-1">
            <FileText className="w-3 h-3" /> All my reports
          </Link>
        </div>
        <div className="table-container">
          <table className="table">
            <thead>
              <tr>
                {['Lab No', 'Patient', 'Study / Modality', 'Final on', 'Turnaround', ''].map(h => (
                  <th key={h} className="th">{h}</th>
                ))}
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-50">
              {!stats ? (
                Array.from({ length: 2 }).map((_, i) => (
                  <tr key={i}><td colSpan={6}><div className="td animate-pulse h-4 bg-gray-100 rounded" /></td></tr>
                ))
              ) : recent.length === 0 ? (
                <tr><td colSpan={6} className="td text-center py-10 text-gray-400">
                  <Monitor className="w-8 h-8 mx-auto mb-2 opacity-30" />
                  <p>No final reports yet</p>
                </td></tr>
              ) : recent.map(r => (
                <tr key={r.studyId} className="hover:bg-gray-50 transition-colors">
                  <td className="td">
                    <span className="font-mono text-xs bg-primary-50 text-primary-700 px-2 py-0.5 rounded">{r.labNo}</span>
                  </td>
                  <td className="td font-medium">{r.patientName ?? '—'}</td>
                  <td className="td">
                    <div>{r.studyDescription}</div>
                    {r.modality && <span className="text-xs bg-gray-100 text-gray-600 px-1.5 py-0.5 rounded">{r.modality}</span>}
                  </td>
                  <td className="td text-gray-500 text-xs">{fmtDateTime(r.finalisedAt)}</td>
                  <td className="td text-gray-500 text-xs">{hrs(r.turnaroundHours)}</td>
                  <td className="td">
                    <Link to={`/doctor/workstation/${r.studyId}`}
                      className="btn-secondary text-xs py-1 px-2.5 flex items-center gap-1 w-fit">
                      <Eye className="w-3 h-3" /> Open
                    </Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  )
}
