import { SidebarBrand } from '../brand/Logo'
import { Outlet, NavLink, useNavigate } from 'react-router-dom'
import { useAuthStore } from '../../store/authStore'
import { LayoutDashboard, LogOut, Stethoscope, FileText, Building2, Clock } from 'lucide-react'
import clsx from 'clsx'
import PaymentBanner from '../common/PaymentBanner'

const navItems = [
  { to: '/doctor/dashboard', label: 'My Cases',    icon: LayoutDashboard },
  { to: '/doctor/reports',   label: 'My Reports',  icon: FileText },
  { to: '/doctor/hours',     label: 'My Profile',  icon: Clock },
  { to: '/doctor/workstation', label: 'Workstation', icon: Stethoscope },
]

export default function DoctorLayout() {
  const { user, logout } = useAuthStore()
  const navigate = useNavigate()
  const handleLogout = () => { logout(); navigate('/login') }

  return (
    <div className="flex h-screen bg-gray-50">
      <aside className="w-64 bg-primary-900 text-white flex flex-col">
        <SidebarBrand subtitle="Radiologist portal" />

        <nav className="flex-1 px-3 py-4 space-y-1">
          {navItems.map(({ to, label, icon: Icon }) => (
            <NavLink key={to} to={to}
              className={({ isActive }) => clsx(
                'flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium transition-colors',
                isActive ? 'bg-white/10 text-white' : 'text-primary-200 hover:bg-white/5 hover:text-white'
              )}>
              <Icon className="w-4 h-4" />
              {label}
            </NavLink>
          ))}
        </nav>

        <div className="px-3 py-4 border-t border-white/10">
          <div className="flex items-center gap-3 px-3 mb-3">
            <div className="w-8 h-8 rounded-full bg-primary-700 flex items-center justify-center text-sm font-semibold shrink-0">
              {user?.fullName?.[0] ?? 'D'}
            </div>
            <div className="min-w-0">
              <div className="text-sm font-medium truncate">{user?.fullName}</div>
              <div className="text-xs text-primary-300">Radiologist</div>
              {user?.centerName && (
                <div className="flex items-center gap-1 mt-0.5">
                  <Building2 className="w-3 h-3 text-primary-300 shrink-0" />
                  <span className="text-xs text-primary-200 truncate">{user.centerName}</span>
                </div>
              )}
            </div>
          </div>
          <button onClick={handleLogout}
            className="flex items-center gap-2 w-full px-3 py-2 rounded-lg text-primary-200 hover:bg-white/5 hover:text-white text-sm transition-colors">
            <LogOut className="w-4 h-4" /> Logout
          </button>
        </div>
      </aside>

      <div className="flex-1 flex flex-col min-w-0">
        <PaymentBanner />
        <main className="flex-1 overflow-y-auto p-6">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
