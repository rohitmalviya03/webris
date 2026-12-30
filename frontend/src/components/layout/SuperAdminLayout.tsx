import { SidebarBrand } from '../brand/Logo'
import { Outlet, NavLink, useNavigate } from 'react-router-dom'
import { useAuthStore } from '../../store/authStore'
import { LayoutDashboard, Building2, Users, LogOut, Shield, Crown, IndianRupee, Inbox, ReceiptText } from 'lucide-react'
import clsx from 'clsx'

const navItems = [
  { to: '/admin/dashboard', label: 'Dashboard',  icon: LayoutDashboard },
  { to: '/admin/centers',   label: 'Centers',    icon: Building2 },
  { to: '/admin/users',     label: 'Users',      icon: Users },
  { to: '/admin/plan-requests', label: 'Plan Requests', icon: Crown },
  { to: '/admin/pricing', label: 'Pricing', icon: IndianRupee },
  { to: '/admin/invoices', label: 'Invoices & Emails', icon: ReceiptText },
  { to: '/admin/leads', label: 'Quote Requests', icon: Inbox },
]

export default function SuperAdminLayout() {
  const { user, logout } = useAuthStore()
  const navigate = useNavigate()
  const handleLogout = () => { logout(); navigate('/login') }

  return (
    <div className="flex h-screen bg-gray-50">
      <aside className="w-64 bg-primary-900 text-white flex flex-col flex-shrink-0">
        {/* Logo */}
        <SidebarBrand subtitle="Super admin" />

        <nav className="flex-1 px-3 py-4 space-y-1">
          {navItems.map(({ to, label, icon: Icon }) => (
            <NavLink key={to} to={to}
              className={({ isActive }) => clsx(
                'flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium transition-colors',
                isActive
                  ? 'bg-white/10 text-white'
                  : 'text-primary-200 hover:bg-white/5 hover:text-white'
              )}>
              <Icon className="w-4 h-4" />
              {label}
            </NavLink>
          ))}
        </nav>

        <div className="px-3 py-4 border-t border-white/10">
          <div className="flex items-center gap-3 px-3 mb-3">
            <div className="w-8 h-8 rounded-full bg-primary-700 flex items-center justify-center text-sm font-semibold">
              {user?.fullName?.[0] ?? 'S'}
            </div>
            <div className="overflow-hidden">
              <div className="text-sm font-medium truncate">{user?.fullName}</div>
              <div className="text-xs text-primary-300">Super Admin</div>
            </div>
          </div>
          <button onClick={handleLogout}
            className="flex items-center gap-2 w-full px-3 py-2 rounded-lg text-primary-200 hover:bg-white/5 hover:text-white text-sm transition-colors">
            <LogOut className="w-4 h-4" /> Logout
          </button>
        </div>
      </aside>

      <main className="flex-1 overflow-y-auto p-6">
        <Outlet />
      </main>
    </div>
  )
}
