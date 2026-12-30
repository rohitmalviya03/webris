import { useQuery } from '@tanstack/react-query'
import api from '../../services/api'

export interface ReportHeader {
  branchId: number
  branchName: string
  mainBranch: boolean
  centerName: string
  title: string | null
  tagline: string | null
  address: string | null
  phone: string | null
  email: string | null
  website: string | null
  registration: string | null
  footer: string | null
  letterheadMode: 'SYSTEM' | 'PREPRINTED'
  headerSpaceMm: number
  footerSpaceMm: number
  logoUrl: string | null
}

/** Header of a branch (null = main branch) for printing. */
export function useReportHeader(branchId: number | null | undefined, enabled = true) {
  return useQuery<ReportHeader>({
    queryKey: ['report-header', branchId ?? 'main'],
    queryFn: () => api.get('/branches/header', { params: { branchId: branchId ?? undefined } }).then(r => r.data),
    enabled,
    staleTime: 5 * 60 * 1000,
  })
}

/**
 * The top of a printed report or bill: logo, name and contact lines; or, for pre-printed
 * letterhead paper, an empty space of the chosen height (outlined on screen, blank on paper).
 */
export function LetterheadTop({ h, docTitle }: { h: ReportHeader | undefined; docTitle: string }) {
  if (!h) return <div className="h-24" />
  if (h.letterheadMode === 'PREPRINTED') {
    return (
      <div>
        <div style={{ height: `${h.headerSpaceMm}mm` }}
          className="border-2 border-dashed border-gray-200 rounded-lg flex items-center justify-center text-xs text-gray-400 print:border-0">
          <span className="print:hidden">Space for your printed letterhead ({h.headerSpaceMm} mm)</span>
        </div>
        <p className="text-center text-sm font-semibold tracking-[0.2em] text-gray-700 mt-4 mb-6">{docTitle}</p>
      </div>
    )
  }
  const contact = [h.phone ? `Ph: ${h.phone}` : null, h.email, h.website].filter(Boolean)
  return (
    <div className="mb-6">
      <div className="flex items-center gap-5 pb-4 border-b-2 border-gray-800">
        {h.logoUrl && <img src={h.logoUrl} alt="" className="h-16 w-auto max-w-[120px] object-contain" />}
        <div className={h.logoUrl ? 'text-left' : 'text-center flex-1'}>
          <div className="text-2xl font-bold text-gray-900 leading-tight">{h.title || h.centerName}</div>
          {h.tagline && <div className="text-sm italic text-gray-600">{h.tagline}</div>}
          {!h.mainBranch && <div className="text-xs font-medium text-gray-700 mt-1">{h.branchName}</div>}
          {h.address && <div className="text-xs text-gray-600 mt-0.5">{h.address}</div>}
          {contact.length > 0 && <div className="text-xs text-gray-600">{contact.join('   ')}</div>}
          {h.registration && <div className="text-xs text-gray-500">{h.registration}</div>}
        </div>
      </div>
      <p className="text-center text-sm font-semibold tracking-[0.2em] text-gray-700 mt-4">{docTitle}</p>
    </div>
  )
}

/** Small print at the end of a report, and bottom space for pre-printed paper. */
export function LetterheadBottom({ h }: { h: ReportHeader | undefined }) {
  if (!h) return null
  return (
    <>
      {h.footer && <p className="text-[11px] text-gray-500 text-center mt-8 whitespace-pre-wrap">{h.footer}</p>}
      {h.letterheadMode === 'PREPRINTED' && h.footerSpaceMm > 0 && <div style={{ height: `${h.footerSpaceMm}mm` }} />}
    </>
  )
}
