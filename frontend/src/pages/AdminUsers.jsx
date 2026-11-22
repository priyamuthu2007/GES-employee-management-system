import { useEffect, useState } from 'react'
import { ShieldCheck, UserPlus, Users } from 'lucide-react'
import api from '../api'

export default function AdminUsers() {
  const [users, setUsers] = useState([])
  const [form, setForm] = useState({ name: '', email: '', password: '', role: 'VIEWER' })
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  async function load() {
    try { const { data } = await api.get('/admin/users'); setUsers(data); setError('') }
    catch { setError('User access could not be loaded.') }
  }
  useEffect(() => { load() }, [])
  async function create(event) {
    event.preventDefault(); setBusy(true); setError(''); setNotice('')
    try {
      await api.post('/admin/users', form)
      setForm({ name: '', email: '', password: '', role: 'VIEWER' })
      setNotice('User account created.')
      await load()
    } catch (e) { setError(e.response?.data?.message || 'Could not create this account.') }
    finally { setBusy(false) }
  }
  async function changeEnabled(account) {
    try { await api.put(`/admin/users/${account.id}/enabled`, null, { params: { enabled: !account.enabled } }); await load() }
    catch { setError('Could not update account access.') }
  }
  return <div className="admin-users-page">
    <div className="page-heading"><div><p className="eyebrow">ADMINISTRATION</p><h1>User access<span className="heading-period">.</span></h1><p className="heading-subtitle">Create accounts and manage team permissions.</p></div></div>
    <div className="admin-users-grid">
      <section className="panel profile-section"><div className="section-title"><span className="section-icon lavender"><UserPlus size={17} /></span><div><h2>Create a user</h2><p>Invite a colleague with a role</p></div></div><form className="upload-form admin-user-form" onSubmit={create}><label>Full name<input required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} /></label><label>Email address<input required type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} /></label><label>Temporary password<input required type="password" minLength="12" value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} /><small>At least 12 characters. Share securely with the new user.</small></label><label>Role<select value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value })}><option value="VIEWER">Viewer</option><option value="HR_ADMIN">HR Admin</option><option value="SUPER_ADMIN">Super Admin</option></select></label><button className="button button-primary" disabled={busy}>{busy ? 'Creating…' : 'Create account'}</button>{error && <div className="inline-error">{error}</div>}{notice && <span className="upload-message">{notice}</span>}</form></section>
      <section className="panel admin-list-panel"><div className="section-title"><span className="section-icon mint"><Users size={17} /></span><div><h2>Accounts</h2><p>Manage sign-in and application roles</p></div></div>{users.length ? users.map((account) => <div className="admin-user-row" key={account.id}><div className="admin-user-avatar">{account.name.split(' ').map((part) => part[0]).slice(0, 2).join('')}</div><div className="admin-user-identity"><strong>{account.name}</strong><span>{account.email}</span></div><span className={`role-chip role-${account.role.toLowerCase()}`}><ShieldCheck size={12} />{account.role.replaceAll('_', ' ')}</span><button className={`button button-small ${account.enabled ? 'button-quiet' : 'button-outline'}`} onClick={() => changeEnabled(account)}>{account.enabled ? 'Disable' : 'Enable'}</button></div>) : !error && <div className="empty-qualifications">No user accounts found.</div>}</section>
    </div>
  </div>
}
