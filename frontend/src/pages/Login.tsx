import { useState } from 'react'
import { useNavigate, Link } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Eye, EyeOff, Loader2 } from 'lucide-react'
import { LogoMark } from '../components/brand/Logo'
import { ReadingRoom } from './Home'
import toast from 'react-hot-toast'
import api from '../services/api'
import { useAuthStore } from '../store/authStore'

const schema = z.object({
  identifier: z.string().min(1, 'Email or mobile is required'),
  password: z.string().min(1, 'Password is required'),
})
type FormData = z.infer<typeof schema>

export default function Login() {
  const navigate = useNavigate()
  const login = useAuthStore(s => s.login)
  const [showPass, setShowPass] = useState(false)
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<FormData>({
    resolver: zodResolver(schema),
  })

  const onSubmit = async (data: FormData) => {
    try {
      const res = await api.post('/auth/login', data)
      login(res.data)
      toast.success(`Welcome, ${res.data.fullName}!`)
      if (res.data.role === 'SUPER_ADMIN') {
        navigate('/admin/dashboard')
      } else if (res.data.role === 'RADIOLOGIST') {
        navigate('/doctor/dashboard')
      } else {
        navigate('/center/dashboard')
      }
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message
      toast.error(msg ?? 'Invalid credentials')
    }
  }

  return (
    <div className="min-h-screen grid lg:grid-cols-[1.05fr_1fr] bg-[#FAFBFB]">
      {/* Left: reading room */}
      <aside className="hidden lg:flex flex-col justify-between bg-primary-900 px-12 xl:px-16 py-12 text-white">
        <Link to="/" className="flex items-center gap-2.5 w-fit rounded focus:outline-none focus-visible:ring-2 focus-visible:ring-primary-300">
          <LogoMark size={30} onDark />
          <span className="font-display text-lg font-semibold">LabNexa RIS</span>
        </Link>
        <div className="max-w-lg">
          <ReadingRoom />
          <p className="mt-10 font-display text-[28px] leading-[1.2] font-semibold tracking-tight">
            Every scan, from the front desk to the final report.
          </p>
          <p className="mt-3 text-primary-200 leading-relaxed">
            Registration, billing, PACS images and reporting for every branch of your centre.
          </p>
        </div>
        <p className="text-sm text-primary-300">LabNexa RIS, by LabNexa</p>
      </aside>

      {/* Right: form */}
      <main className="flex flex-col justify-center px-6 sm:px-12 py-12">
        <div className="w-full max-w-sm mx-auto">
          <Link to="/" className="lg:hidden flex items-center gap-2.5 mb-10 w-fit">
            <LogoMark size={28} />
            <span className="font-display text-lg font-semibold text-gray-900">LabNexa RIS</span>
          </Link>

          <h1 className="font-display text-[32px] leading-tight font-semibold tracking-tight text-gray-900">Sign in</h1>
          <p className="mt-2 text-gray-500">Use your email, mobile number or username (like priya@yourcentre).</p>

          <form onSubmit={handleSubmit(onSubmit)} className="mt-8 space-y-5">
            <div>
              <label className="label" htmlFor="identifier">Email, mobile or username</label>
              <input id="identifier" {...register('identifier')} className="input py-2.5 text-[15px]" autoComplete="username" />
              {errors.identifier && <p className="text-red-600 text-xs mt-1">{errors.identifier.message}</p>}
            </div>
            <div>
              <label className="label" htmlFor="password">Password</label>
              <div className="relative">
                <input id="password" {...register('password')} type={showPass ? 'text' : 'password'}
                  className="input py-2.5 text-[15px] pr-10" autoComplete="current-password" />
                <button type="button" onClick={() => setShowPass(v => !v)}
                  aria-label={showPass ? 'Hide password' : 'Show password'}
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-gray-400 hover:text-gray-700">
                  {showPass ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
              </div>
              {errors.password && <p className="text-red-600 text-xs mt-1">{errors.password.message}</p>}
            </div>
            <button type="submit" disabled={isSubmitting} className="btn-primary w-full justify-center py-3 text-[15px]">
              {isSubmitting ? <><Loader2 className="w-4 h-4 animate-spin" /> Signing in</> : 'Sign in'}
            </button>
          </form>

          <p className="mt-8 text-sm text-gray-500">
            Forgot your password? Ask your centre admin to reset it.
          </p>
          <p className="mt-10 text-sm">
            <Link to="/" className="text-gray-500 hover:text-gray-900">Back to home page</Link>
          </p>
        </div>
      </main>
    </div>
  )
}
