import { useState } from 'react'
import { Link } from 'react-router-dom'
import axios from 'axios'
import { Check, Loader2 } from 'lucide-react'

/* ─────────────────────────────────────────────────────────────────────────────
   Public home page for LabNexa RIS. No pricing here: visitors ask for a quote.
   Palette: ink #10212E · slate #4E606C · film #E6ECEF · paper #FAFBFB
            reading room #13293A · steel #2C6E8F
   ──────────────────────────────────────────────────────────────────────────── */

const display = { fontFamily: '"Familjen Grotesk", "IBM Plex Sans", system-ui, sans-serif' }
const body = { fontFamily: '"IBM Plex Sans", system-ui, sans-serif' }

const WORKFLOW = [
  { title: 'Register and bill', text: 'Patient, study and bill on one screen at the front desk. Prices come from your test list.' },
  { title: 'Scan', text: 'The technician marks the scan done. Images reach PACS and link to the study by accession number.' },
  { title: 'Assign', text: 'Send the case to a radiologist in the centre or reporting from home.' },
  { title: 'Report', text: 'The radiologist reads the images and writes the report from a template.' },
  { title: 'Print and deliver', text: 'A finished report prints with your branch name, address and phone.' },
]

const FEATURE_GROUPS = [
  {
    name: 'Front desk',
    items: [
      ['Registration with billing', 'Create the patient, the study and the bill together. Discounts and payment mode are recorded with the bill.'],
      ['Test list and prices', 'Keep one test list for the centre and set a different price at each branch when you need to.'],
      ['Printable bills', 'Every bill carries an invoice number and the address of the branch that made it.'],
    ],
  },
  {
    name: 'Reporting',
    items: [
      ['Viewer beside the report', 'Radiologists see the DICOM images next to the report editor. Centres that report without images can turn the viewer off.'],
      ['Templates', 'Write a template once per study type, check it in print preview, or paste an existing Word report to start one.'],
      ['Report from anywhere', 'Assigned cases appear on the radiologist’s worklist wherever they log in.'],
    ],
  },
  {
    name: 'Running the centre',
    items: [
      ['Branches', 'Each branch has its own manager, staff, prices and daily collection report. The owner sees all of them.'],
      ['Roles for every desk', 'Receptionist, technician, radiologist, branch manager and centre admin each see only their own work.'],
      ['Deletions with a reason', 'Staff ask, the branch manager decides with a written reason, and every deletion is kept in the audit log.'],
      ['Image storage you choose', 'Keep images for 6 months, 1, 3 or 5 years. Each centre’s data is kept separate from every other centre.'],
    ],
  },
]

const MODALITIES = ['CT', 'MRI', 'X-ray', 'Ultrasound', 'Mammography', 'PET', 'Fluoroscopy', 'Nuclear medicine']
const CASES = ['Under 300', '300 – 1,000', '1,000 – 3,000', 'More than 3,000']
const BRANCHES = ['1', '2 – 5', '6 – 20', 'More than 20']
const VIEWER = [['YES', 'Yes'], ['NO', 'No, report only'], ['NOT_SURE', 'Not sure yet']] as const

/* ── Hero: the reading room ─────────────────────────────────────────────── */

export function ReadingRoom() {
  return (
    <div
      className="relative rounded-[20px] p-3 sm:p-4 shadow-[0_30px_80px_-30px_rgba(19,41,58,0.55)]"
      style={{ background: '#13293A' }}
      aria-hidden="true"
    >
      <div className="grid grid-cols-1 sm:grid-cols-[1.15fr_1fr] gap-3">
        {/* Viewer */}
        <div className="relative rounded-xl overflow-hidden aspect-square" style={{ background: '#081521' }}>
          <svg viewBox="0 0 300 300" className="w-full h-full">
            <defs>
              <radialGradient id="body" cx="50%" cy="52%" r="50%">
                <stop offset="0%" stopColor="#8A9AA6" />
                <stop offset="70%" stopColor="#56666F" />
                <stop offset="100%" stopColor="#2A3943" />
              </radialGradient>
              <radialGradient id="organ" cx="50%" cy="50%" r="50%">
                <stop offset="0%" stopColor="#B8C4CC" />
                <stop offset="100%" stopColor="#7E8E98" />
              </radialGradient>
            </defs>
            <ellipse cx="150" cy="160" rx="118" ry="92" fill="url(#body)" />
            <ellipse cx="150" cy="160" rx="104" ry="80" fill="none" stroke="#C9D3D9" strokeOpacity="0.35" strokeWidth="5" />
            <ellipse cx="102" cy="150" rx="34" ry="44" fill="#22323C" />
            <ellipse cx="198" cy="150" rx="34" ry="44" fill="#22323C" />
            <ellipse cx="150" cy="146" rx="20" ry="24" fill="url(#organ)" />
            <circle cx="150" cy="222" r="15" fill="#E4EAEE" />
            <circle cx="150" cy="222" r="7" fill="#3E4E58" />
            <path d="M120 236 Q150 250 180 236" stroke="#E4EAEE" strokeWidth="5" fill="none" strokeLinecap="round" />
            {/* measurement */}
            <line x1="182" y1="118" x2="222" y2="176" stroke="#7FC4E0" strokeWidth="1.5" />
            <circle cx="182" cy="118" r="3" fill="#7FC4E0" />
            <circle cx="222" cy="176" r="3" fill="#7FC4E0" />
            <text x="226" y="150" fill="#7FC4E0" fontSize="11" fontFamily="IBM Plex Sans">7.2 cm</text>
          </svg>
          <div className="absolute top-2.5 left-3 text-[10px] leading-4 text-[#9FB3C0]" style={body}>
            <div>CT Chest Axial</div>
            <div>Slice 42 of 120</div>
          </div>
          <div className="absolute bottom-2.5 right-3 text-[10px] leading-4 text-[#9FB3C0] text-right" style={body}>
            <div>W 400 L 40</div>
            <div>5 mm</div>
          </div>
        </div>

        {/* Report */}
        <div className="rounded-xl bg-[#FAFBFB] p-4 flex flex-col text-[#10212E]" style={body}>
          <div className="flex items-center justify-between pb-3 border-b border-[#E6ECEF]">
            <div>
              <div className="text-[13px] font-semibold">Ramesh Verma, 54 M</div>
              <div className="text-[11px] text-[#4E606C]">LAB-24117, CT Chest</div>
            </div>
            <span className="text-[10px] font-medium px-2 py-0.5 rounded-full bg-[#E3EFF4] text-[#2C6E8F]">Reporting</span>
          </div>
          <div className="pt-3 space-y-3 text-[11.5px] leading-[1.55]">
            <div>
              <div className="font-semibold text-[#2C6E8F] mb-0.5">Findings</div>
              <p className="text-[#3B4C57]">Lungs are clear. No pleural effusion. Mediastinal structures are normal in size.</p>
            </div>
            <div>
              <div className="font-semibold text-[#2C6E8F] mb-0.5">Impression</div>
              <p className="text-[#3B4C57]">
                No acute abnormality
                <span className="inline-block w-[2px] h-[13px] bg-[#2C6E8F] align-[-2px] ml-0.5 motion-safe:animate-pulse" />
              </p>
            </div>
          </div>
          <div className="mt-auto pt-4 flex gap-2">
            <span className="flex-1 text-center text-[11px] py-1.5 rounded-md border border-[#E6ECEF] text-[#4E606C]">Save draft</span>
            <span className="flex-1 text-center text-[11px] py-1.5 rounded-md bg-[#2C6E8F] text-white">Submit report</span>
          </div>
        </div>
      </div>
    </div>
  )
}

/* ── Quote form ─────────────────────────────────────────────────────────── */

type Form = {
  name: string; centerName: string; city: string; phone: string; email: string
  casesPerMonth: string; branches: string; modalities: string[]; needsViewer: string; message: string; website: string
}

const EMPTY: Form = {
  name: '', centerName: '', city: '', phone: '', email: '',
  casesPerMonth: '', branches: '1', modalities: [], needsViewer: '', message: '', website: '',
}

function Chip({ selected, onClick, children }: { selected: boolean; onClick: () => void; children: React.ReactNode }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={selected}
      className={`px-3.5 py-2 rounded-full text-sm border transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2C6E8F] focus-visible:ring-offset-2 ${
        selected
          ? 'bg-[#10212E] border-[#10212E] text-white'
          : 'bg-white border-[#D5DEE3] text-[#10212E] hover:border-[#10212E]'
      }`}
    >
      {children}
    </button>
  )
}

const inputCls =
  'w-full rounded-lg border border-[#D5DEE3] bg-white px-3.5 py-2.5 text-[15px] text-[#10212E] placeholder:text-[#8A99A3] ' +
  'focus:outline-none focus:border-[#2C6E8F] focus:ring-2 focus:ring-[#2C6E8F]/20'

function Field({ label, optional, children }: { label: string; optional?: boolean; children: React.ReactNode }) {
  return (
    <label className="block">
      <span className="block text-sm font-medium text-[#10212E] mb-1.5">
        {label}{optional && <span className="font-normal text-[#8A99A3]"> (optional)</span>}
      </span>
      {children}
    </label>
  )
}

function QuoteForm() {
  const [f, setF] = useState<Form>(EMPTY)
  const [sending, setSending] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [sentTo, setSentTo] = useState<string | null>(null)

  const set = <K extends keyof Form>(k: K, v: Form[K]) => setF(prev => ({ ...prev, [k]: v }))
  const toggleModality = (m: string) =>
    set('modalities', f.modalities.includes(m) ? f.modalities.filter(x => x !== m) : [...f.modalities, m])

  const submit = async (e: React.FormEvent) => {
    e.preventDefault()
    setError(null)
    if (!f.casesPerMonth) { setError('Choose how many cases you do in a month.'); return }
    setSending(true)
    try {
      await axios.post('/api/public/contact', { ...f, email: f.email || null, product: 'RIS', source: 'ris.labnexa.in' })
      setSentTo(f.phone)
      setF(EMPTY)
    } catch (err) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message
      setError(msg ?? 'The request did not go through. Check your connection and send it again.')
    } finally {
      setSending(false)
    }
  }

  if (sentTo) {
    return (
      <div className="rounded-2xl bg-white border border-[#E6ECEF] p-8 sm:p-10" role="status">
        <div className="w-11 h-11 rounded-full bg-[#E3EFF4] flex items-center justify-center mb-5">
          <Check className="w-5 h-5 text-[#2C6E8F]" />
        </div>
        <h3 className="text-2xl font-semibold text-[#10212E]" style={display}>Request sent</h3>
        <p className="mt-2 text-[#4E606C] leading-relaxed max-w-md">
          We will call you on {sentTo} with a quote for your centre and set up a demo if you would like one.
        </p>
        <button onClick={() => setSentTo(null)} className="mt-6 text-sm font-medium text-[#2C6E8F] hover:underline">
          Send another request
        </button>
      </div>
    )
  }

  return (
    <form onSubmit={submit} className="rounded-2xl bg-white border border-[#E6ECEF] p-6 sm:p-8 space-y-6" noValidate={false}>
      {/* honeypot */}
      <input type="text" name="website" tabIndex={-1} autoComplete="off" value={f.website}
        onChange={e => set('website', e.target.value)} className="hidden" aria-hidden="true" />

      <div className="grid sm:grid-cols-2 gap-4">
        <Field label="Your name">
          <input required maxLength={120} value={f.name} onChange={e => set('name', e.target.value)} className={inputCls} autoComplete="name" />
        </Field>
        <Field label="Centre name">
          <input required maxLength={200} value={f.centerName} onChange={e => set('centerName', e.target.value)} className={inputCls} autoComplete="organization" />
        </Field>
        <Field label="Phone">
          <input required type="tel" inputMode="tel" pattern="[+0-9 ()\-]{8,20}" maxLength={20} value={f.phone}
            onChange={e => set('phone', e.target.value)} className={inputCls} autoComplete="tel" placeholder="98765 43210" />
        </Field>
        <Field label="Email" optional>
          <input type="email" maxLength={160} value={f.email} onChange={e => set('email', e.target.value)} className={inputCls} autoComplete="email" />
        </Field>
        <Field label="City" optional>
          <input maxLength={120} value={f.city} onChange={e => set('city', e.target.value)} className={inputCls} autoComplete="address-level2" />
        </Field>
        <Field label="Branches">
          <select value={f.branches} onChange={e => set('branches', e.target.value)} className={inputCls}>
            {BRANCHES.map(b => <option key={b} value={b}>{b}</option>)}
          </select>
        </Field>
      </div>

      <fieldset>
        <legend className="text-sm font-medium text-[#10212E] mb-2">Cases per month</legend>
        <div className="flex flex-wrap gap-2">
          {CASES.map(c => <Chip key={c} selected={f.casesPerMonth === c} onClick={() => set('casesPerMonth', c)}>{c}</Chip>)}
        </div>
      </fieldset>

      <fieldset>
        <legend className="text-sm font-medium text-[#10212E] mb-2">
          Modalities <span className="font-normal text-[#8A99A3]">(choose all you have)</span>
        </legend>
        <div className="flex flex-wrap gap-2">
          {MODALITIES.map(m => <Chip key={m} selected={f.modalities.includes(m)} onClick={() => toggleModality(m)}>{m}</Chip>)}
        </div>
      </fieldset>

      <fieldset>
        <legend className="text-sm font-medium text-[#10212E] mb-2">Do your radiologists need the image viewer?</legend>
        <div className="flex flex-wrap gap-2">
          {VIEWER.map(([v, l]) => <Chip key={v} selected={f.needsViewer === v} onClick={() => set('needsViewer', v)}>{l}</Chip>)}
        </div>
      </fieldset>

      <Field label="Anything else" optional>
        <textarea rows={3} maxLength={2000} value={f.message} onChange={e => set('message', e.target.value)}
          className={`${inputCls} resize-none`} placeholder="The software you use today, when you want to start, questions" />
      </Field>

      {error && <p className="text-sm text-[#B3261E]" role="alert">{error}</p>}

      <div className="flex flex-col sm:flex-row sm:items-center gap-3 sm:gap-5">
        <button type="submit" disabled={sending}
          className="inline-flex items-center justify-center gap-2 rounded-lg bg-[#10212E] text-white px-6 py-3 text-[15px] font-medium hover:bg-[#1B3446] disabled:opacity-60 focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2C6E8F] focus-visible:ring-offset-2">
          {sending && <Loader2 className="w-4 h-4 animate-spin" />}
          Request a quote
        </button>
        <span className="text-sm text-[#4E606C]">We will call you on the number you give.</span>
      </div>
    </form>
  )
}

/* ── Page ───────────────────────────────────────────────────────────────── */

export default function Home() {
  return (
    <div className="min-h-screen bg-[#FAFBFB] text-[#10212E]" style={body}>
      {/* Nav */}
      <header className="sticky top-0 z-30 bg-[#FAFBFB]/90 backdrop-blur border-b border-[#E6ECEF]">
        <nav className="max-w-6xl mx-auto px-5 sm:px-8 h-16 flex items-center justify-between">
          <a href="#top" className="flex items-center gap-2.5 focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2C6E8F] rounded">
            <svg width="26" height="26" viewBox="0 0 26 26" aria-hidden="true">
              <rect width="26" height="26" rx="7" fill="#13293A" />
              <circle cx="13" cy="13" r="6.5" fill="none" stroke="#7FC4E0" strokeWidth="2" />
              <circle cx="13" cy="13" r="2" fill="#FAFBFB" />
            </svg>
            <span className="text-[17px] font-semibold tracking-tight" style={display}>LabNexa RIS</span>
          </a>
          <div className="flex items-center gap-1 sm:gap-6 text-sm">
            <a href="#workflow" className="hidden md:inline text-[#4E606C] hover:text-[#10212E]">How it works</a>
            <a href="#features" className="hidden md:inline text-[#4E606C] hover:text-[#10212E]">Features</a>
            <Link to="/login" className="px-3 py-2 text-[#10212E] font-medium hover:text-[#2C6E8F]">Sign in</Link>
            <a href="#quote" className="rounded-lg bg-[#10212E] text-white px-4 py-2 font-medium hover:bg-[#1B3446]">Get a quote</a>
          </div>
        </nav>
      </header>

      {/* Hero */}
      <section id="top" className="max-w-6xl mx-auto px-5 sm:px-8 pt-16 sm:pt-24 pb-20 sm:pb-28">
        <div className="grid lg:grid-cols-[1fr_1.05fr] gap-14 lg:gap-16 items-center">
          <div>
            <h1 className="text-[42px] leading-[1.04] sm:text-[58px] font-semibold tracking-[-0.025em]" style={display}>
              Every scan, from the front desk to the final report.
            </h1>
            <p className="mt-6 text-lg leading-[1.6] text-[#4E606C] max-w-[34rem]">
              A radiology information system for diagnostic centres in India. Registration, billing,
              PACS images and reporting work together, in every branch you run.
            </p>
            <div className="mt-9 flex flex-wrap items-center gap-3">
              <a href="#quote" className="rounded-lg bg-[#10212E] text-white px-6 py-3 text-[15px] font-medium hover:bg-[#1B3446] focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2C6E8F] focus-visible:ring-offset-2">
                Get a quote for your centre
              </a>
              <a href="#workflow" className="rounded-lg px-5 py-3 text-[15px] font-medium text-[#10212E] border border-[#D5DEE3] hover:border-[#10212E]">
                See how it works
              </a>
            </div>
            <p className="mt-8 text-sm text-[#4E606C]">
              Works with CT, MRI, X-ray, ultrasound, mammography and more. Runs in the browser, nothing to install at the front desk.
            </p>
          </div>
          <ReadingRoom />
        </div>
      </section>

      {/* Workflow */}
      <section id="workflow" className="border-t border-[#E6ECEF] bg-white">
        <div className="max-w-6xl mx-auto px-5 sm:px-8 py-20 sm:py-24">
          <div className="max-w-2xl">
            <h2 className="text-3xl sm:text-[40px] leading-[1.1] font-semibold tracking-[-0.02em]" style={display}>
              One study, five steps, no paper in between.
            </h2>
            <p className="mt-4 text-[17px] leading-[1.6] text-[#4E606C]">
              Each person sees the cases waiting for them. The study moves on as soon as their step is done.
            </p>
          </div>
          <ol className="mt-14 grid sm:grid-cols-2 lg:grid-cols-5 gap-x-6 gap-y-10">
            {WORKFLOW.map((s, i) => (
              <li key={s.title} className="relative">
                <div className="flex items-center gap-3 mb-4">
                  <span className="w-8 h-8 rounded-full border-2 border-[#2C6E8F] text-[#2C6E8F] text-sm font-semibold flex items-center justify-center" style={display}>
                    {i + 1}
                  </span>
                  {i < WORKFLOW.length - 1 && <span className="hidden lg:block flex-1 h-px bg-[#D5DEE3]" />}
                </div>
                <h3 className="text-[17px] font-semibold" style={display}>{s.title}</h3>
                <p className="mt-1.5 text-[15px] leading-[1.55] text-[#4E606C]">{s.text}</p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      {/* Features */}
      <section id="features" className="border-t border-[#E6ECEF]">
        <div className="max-w-6xl mx-auto px-5 sm:px-8 py-20 sm:py-24">
          <h2 className="text-3xl sm:text-[40px] leading-[1.1] font-semibold tracking-[-0.02em] max-w-2xl" style={display}>
            Built around how a diagnostic centre actually runs.
          </h2>
          <div className="mt-14 divide-y divide-[#E6ECEF] border-t border-[#E6ECEF]">
            {FEATURE_GROUPS.map(g => (
              <div key={g.name} className="grid md:grid-cols-[220px_1fr] gap-6 md:gap-10 py-10">
                <h3 className="text-xl font-semibold text-[#2C6E8F]" style={display}>{g.name}</h3>
                <dl className="grid sm:grid-cols-2 gap-x-10 gap-y-8">
                  {g.items.map(([t, d]) => (
                    <div key={t}>
                      <dt className="text-[16px] font-semibold">{t}</dt>
                      <dd className="mt-1.5 text-[15px] leading-[1.6] text-[#4E606C]">{d}</dd>
                    </div>
                  ))}
                </dl>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* Quote */}
      <section id="quote" className="border-t border-[#E6ECEF]" style={{ background: '#13293A' }}>
        <div className="max-w-6xl mx-auto px-5 sm:px-8 py-20 sm:py-24 grid lg:grid-cols-[1fr_1.35fr] gap-12 lg:gap-16">
          <div className="text-white">
            <h2 className="text-3xl sm:text-[40px] leading-[1.1] font-semibold tracking-[-0.02em]" style={display}>
              Get a quote for your centre.
            </h2>
            <p className="mt-5 text-[17px] leading-[1.6] text-[#B9C8D2] max-w-md">
              The price depends on your monthly cases, branches and whether you need the image viewer.
              Tell us a little about your centre and we will send a quote and show you a live demo.
            </p>
            <p className="mt-6 text-[15px] text-[#B9C8D2]">
              Prefer email? Write to{' '}
              <a href="mailto:hello@labnexa.in" className="text-white underline underline-offset-4 decoration-[#7FC4E0] hover:decoration-white">hello@labnexa.in</a>
            </p>
            <ul className="mt-8 space-y-3 text-[15px] text-[#DCE5EB]">
              {['A live demo of the full workflow', 'A quote for your actual case volume', 'Start with one branch, add branches and radiologists later'].map(t => (
                <li key={t} className="flex gap-3">
                  <Check className="w-4 h-4 mt-1 text-[#7FC4E0] flex-shrink-0" /> {t}
                </li>
              ))}
            </ul>
          </div>
          <QuoteForm />
        </div>
      </section>

      {/* Footer */}
      <footer className="bg-[#FAFBFB]">
        <div className="max-w-6xl mx-auto px-5 sm:px-8 py-8 flex flex-col sm:flex-row gap-3 sm:items-center justify-between text-sm text-[#4E606C]">
          <span>LabNexa RIS, by <a href="https://labnexa.in" className="hover:text-[#10212E] underline-offset-2 hover:underline">LabNexa</a></span>
          <div className="flex gap-5">
            <a href="mailto:hello@labnexa.in" className="hover:text-[#10212E]">hello@labnexa.in</a>
            <a href="#quote" className="hover:text-[#10212E]">Contact</a>
            <Link to="/login" className="hover:text-[#10212E]">Sign in</Link>
          </div>
        </div>
      </footer>
    </div>
  )
}
