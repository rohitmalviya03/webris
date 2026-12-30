import { useAuthStore } from '../../store/authStore'
import { fmtDateTime } from '../../utils/date'

export interface TemplatePreviewData {
  templateName: string
  studyDescription?: string | null
  modality?: string | null
  clinicalHistoryTemplate?: string | null
  findingsTemplate?: string | null
  impressionTemplate?: string | null
  conclusionTemplate?: string | null
  recommendationsTemplate?: string | null
}

/**
 * Shows a template laid out like the printed radiology report, filled with sample patient
 * details, so the format can be checked before the template is saved.
 */
export default function TemplatePreview({ data }: { data: TemplatePreviewData }) {
  const user = useAuthStore(s => s.user)
  const sections = [
    { title: 'CLINICAL HISTORY', content: data.clinicalHistoryTemplate },
    { title: 'FINDINGS',         content: data.findingsTemplate },
    { title: 'IMPRESSION',       content: data.impressionTemplate },
    { title: 'CONCLUSION',       content: data.conclusionTemplate },
    { title: 'RECOMMENDATIONS',  content: data.recommendationsTemplate },
  ].filter(s => s.content && s.content.trim())

  return (
    <div className="bg-gray-100 rounded-xl p-4 max-h-[70vh] overflow-y-auto">
      <p className="text-xs text-gray-500 mb-3 text-center">
        Preview with sample patient details. Real reports use the patient, study and radiologist of each case.
      </p>
      <div className="bg-white border rounded-lg shadow-sm p-8 max-w-2xl mx-auto">
        <div className="text-center border-b-2 border-gray-800 pb-5 mb-6">
          <h1 className="text-2xl font-bold text-gray-900 uppercase">
            {user?.centerName ?? 'Diagnostic Center'}
          </h1>
          <p className="text-sm text-gray-500 mt-1 font-semibold tracking-widest">RADIOLOGY REPORT</p>
        </div>

        <div className="grid grid-cols-2 gap-x-8 gap-y-3 mb-6 text-sm">
          {[
            ['Patient Name', 'Sample Patient (45 Y / M)'],
            ['Lab No',       'SAMPLE-0001'],
            ['Study',        data.studyDescription?.trim() || data.templateName || '—'],
            ['Modality',     data.modality || '—'],
            ['Radiologist',  'Dr. Radiologist, MD'],
            ['Report Date',  fmtDateTime(new Date().toISOString())],
          ].map(([label, value]) => (
            <div key={label} className="flex gap-2">
              <span className="text-gray-500 font-medium min-w-[110px]">{label}:</span>
              <span className="text-gray-900 font-semibold">{value}</span>
            </div>
          ))}
        </div>

        <hr className="border-gray-300 mb-5" />

        {sections.length === 0 ? (
          <p className="text-sm text-gray-400 text-center py-8">
            Nothing to preview yet. Fill in at least one section (for example Findings).
          </p>
        ) : sections.map(section => (
          <div key={section.title} className="mb-5">
            <h3 className="text-xs font-bold text-primary-700 uppercase tracking-widest mb-2 border-b border-primary-100 pb-1">
              {section.title}
            </h3>
            <p className="text-sm text-gray-800 whitespace-pre-wrap leading-relaxed">{section.content}</p>
          </div>
        ))}

        <hr className="border-gray-300 my-8" />

        <div className="flex justify-end mt-4">
          <div className="text-center min-w-[180px]">
            <div className="h-12" />
            <div className="border-t border-gray-500 pt-2">
              <p className="text-sm font-bold text-gray-900">Dr. Radiologist</p>
              <p className="text-xs text-gray-500">MD</p>
              <p className="text-xs text-gray-500 italic">Radiologist</p>
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}
