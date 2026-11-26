import { NavLink } from 'react-router-dom'
import { Building2, ChevronDown, LayoutDashboard, LogOut, Search, ShieldCheck, Users } from 'lucide-react'

export function AppShell({ user, onLogout, children }) {
  const initials = user?.name?.split(' ').map((part) => part[0]).slice(0, 2).join('') || 'EH'
  return <div className="app-layout">
    <aside className="sidebar">
      <div className="brand"><div className="brand-mark"><Building2 size={20} /></div><span>employee<span className="brand-accent">hub</span></span></div>
      <div className="workspace-label">WORKSPACE</div>
      <nav className="side-nav">
        <NavLink to="/" end><LayoutDashboard size={18} /> Dashboard</NavLink>
        <NavLink to="/employees"><Users size={18} /> Employees <span className="nav-shortcut"><Search size={14} /></span></NavLink>
        <NavLink to="/departments"><Building2 size={18} /> Departments</NavLink>
        {user?.role === 'SUPER_ADMIN' && <NavLink to="/admin/users"><ShieldCheck size={18} /> User access</NavLink>}
      </nav>
      <div className="sidebar-bottom">
        <div className="help-card"><div className="help-dot" /><div><strong>People first</strong><span>Your team, organized.</span></div></div>
        <div className="sidebar-foot">EMPLOYEEHUB <span>v1.0</span></div>
      </div>
    </aside>
    <main className="main-area">
      <header className="topbar">
        <div className="mobile-brand"><Building2 size={19} /> EmployeeHub</div>
        <div className="topbar-right">
          <div className="user-avatar">{initials}</div>
          <div className="user-meta"><strong>{user?.name}</strong><span>{user?.role?.replace('_', ' ')}</span></div>
          <ChevronDown size={16} className="user-chevron" />
          <button className="icon-button logout-button" title="Log out" onClick={onLogout}><LogOut size={17} /></button>
        </div>
      </header>
      <div className="page-content">{children}</div>
    </main>
  </div>
}
