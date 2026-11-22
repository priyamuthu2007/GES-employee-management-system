import { useEffect, useState } from 'react'
import { ArrowDownToLine, ArrowRight, ArrowUpRight, BriefcaseBusiness, Clock3, FileWarning, Plus, Search, Users, UserRoundCheck, UserRoundX } from 'lucide-react'
import { Link } from 'react-router-dom'
import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from 'recharts'
import api from '../api'
import Avatar from '../components/Avatar'
import StatusBadge from '../components/StatusBadge'
import EmployeeForm from '../components/EmployeeForm'

const COLORS = ['#6873d9', '#50b99c', '#f1b85e', '#e58494', '#9d83cc', '#58a8c4']
const number = (value) => Number(value || 0).toLocaleString()

export default function Dashboard({ user }) {
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const [showForm, setShowForm] = useState(false)
  const [search, setSearch] = useState('')
  useEffect(() => { api.get('/dashboard').then((r) => setData(r.data)).catch(() => setError('Dashboard data could not be loaded. Please try again.')) }, [])
  if (error) return <div className="page-error">{error} <button className="button button-quiet" onClick={() => { setError(''); api.get('/dashboard').then((r) => setData(r.data)).catch(() => setError('Dashboard data could not be loaded. Please try again.')) }}>Retry</button></div>
  if (!data) return <div className="loading-state"><div className="spinner" /> Loading your dashboard…</div>
  async function saveEmployee(form) { await api.post('/employees', form); setShowForm(false); const { data: next } = await api.get('/dashboard'); setData(next) }
  async function downloadReport() {
    try {
      const { data } = await api.get('/reports/employees.csv', { responseType: 'blob' })
      const url = URL.createObjectURL(data); const link = window.document.createElement('a'); link.href = url; link.download = 'employee-report.csv'; link.click(); window.setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch { setError('The employee report could not be generated.') }
  }
  return <div className="dashboard-page">
    <div className="page-heading dashboard-heading"><div><p className="eyebrow">OVERVIEW</p><h1>Good morning<span className="heading-period">.</span></h1><p className="heading-subtitle">Here’s what’s happening across your team today.</p></div><div className="heading-actions">{['SUPER_ADMIN','HR_ADMIN'].includes(user.role) && <button className="button button-outline" onClick={downloadReport}><ArrowDownToLine size={15} /> Export CSV</button>}{['SUPER_ADMIN','HR_ADMIN'].includes(user.role) && <button className="button button-primary" onClick={() => setShowForm(true)}><Plus size={17} /> Add employee</button>}</div></div>
    <div className="dashboard-search"><Search size={20} /><input value={search} onChange={(e) => setSearch(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && (window.location.href = `/employees?q=${encodeURIComponent(search)}`)} placeholder="Search by name, employee ID, department..." /><span>Enter ↵</span><Link to={`/employees?q=${encodeURIComponent(search)}`} aria-label="Search"><ArrowRight size={18} /></Link></div>
    <section className="stats-grid">
      <Stat icon={<Users />} label="Total employees" value={number(data.totalEmployees)} tone="violet" foot="Across all departments" />
      <Stat icon={<UserRoundCheck />} label="Active employees" value={number(data.activeEmployees)} tone="green" foot="Currently at work" />
      <Stat icon={<UserRoundX />} label="Inactive employees" value={number(data.inactiveEmployees)} tone="amber" foot="Not currently active" />
      <Stat icon={<BriefcaseBusiness />} label="Departments" value={number(data.departmentCount)} tone="blue" foot="Across the organization" />
    </section>
    <section className="dashboard-main-grid">
      <div className="panel department-panel"><div className="panel-heading"><div><h2>Team by department</h2><p>Employee distribution across teams</p></div><span className="panel-icon"><BriefcaseBusiness size={17} /></span></div>
        {data.departments?.length ? <><div className="chart-area"><ResponsiveContainer width="100%" height="100%"><PieChart><Pie data={data.departments} dataKey="count" nameKey="department" innerRadius={69} outerRadius={94} paddingAngle={4} stroke="none">{data.departments.map((entry, index) => <Cell key={entry.department} fill={COLORS[index % COLORS.length]} />)}</Pie><Tooltip formatter={(value) => [`${value} employees`, 'Team']} /></PieChart></ResponsiveContainer><div className="chart-center"><strong>{number(data.totalEmployees)}</strong><span>PEOPLE</span></div></div><div className="department-legend">{data.departments.slice(0, 6).map((entry, index) => <div key={entry.department}><span><i style={{ backgroundColor: COLORS[index % COLORS.length] }} />{entry.department}</span><strong>{entry.count}</strong></div>)}</div></> : <div className="empty-chart">Department data will appear as employees are added.</div>}
      </div>
      <div className="panel expiring-panel"><div className="panel-heading"><div><h2>Certificates expiring</h2><p>Expiring in the next 30 days</p></div><span className="panel-icon warning-icon"><FileWarning size={17} /></span></div>
        {data.expiringDocuments?.length ? <div className="expiring-list">{data.expiringDocuments.map((doc) => <div className="expiring-item" key={doc.id}><Avatar name={doc.employeeName} size="sm" /><div className="expiring-info"><strong>{doc.employeeName}</strong><span>{doc.name}</span></div><span className="expiry-date">{doc.expiryDate}</span></div>)}</div> : <div className="empty-state"><div className="empty-icon"><FileWarning size={19} /></div><strong>All clear</strong><span>No certificates expiring in the next 30 days.</span></div>}
      </div>
    </section>
    <section className="panel recent-panel"><div className="panel-heading recent-heading"><div><h2>Recently added</h2><p>Your newest team members</p></div><Link className="text-link" to="/employees">View directory <ArrowRight size={15} /></Link></div>
      {data.recentEmployees?.length ? <div className="table-wrap"><table><thead><tr><th>EMPLOYEE</th><th>DEPARTMENT</th><th>DESIGNATION</th><th>JOINED</th><th>STATUS</th><th /></tr></thead><tbody>{data.recentEmployees.map((employee) => <tr key={employee.id}><td><Link className="employee-cell" to={`/employees/${employee.id}`}><Avatar name={employee.fullName} photoUrl={employee.photoUrl} size="sm" /><span><strong>{employee.fullName}</strong><small>{employee.employeeId}</small></span></Link></td><td>{employee.department}</td><td>{employee.designation}</td><td>{employee.dateOfJoining || '—'}</td><td><StatusBadge status={employee.status} /></td><td><Link className="row-link" to={`/employees/${employee.id}`}><ArrowUpRight size={17} /></Link></td></tr>)}</tbody></table></div> : <div className="empty-table">No employee records yet. Add your first team member to get started.</div>}
    </section>
    {data.recentlyUpdated?.length > 0 && <div className="updated-note"><Clock3 size={15} /> Recently updated: {data.recentlyUpdated.slice(0, 3).map((item) => item.fullName).join(', ')}</div>}
    {showForm && <EmployeeForm onClose={() => setShowForm(false)} onSave={saveEmployee} />}
  </div>
}

function Stat({ icon, label, value, tone, foot }) {
  return <div className="stat-card"><div className="stat-top"><span className={`stat-icon ${tone}`}>{icon}</span><span className="stat-trend"><ArrowUpRight size={14} /></span></div><span className="stat-label">{label}</span><strong className="stat-value">{value}</strong><span className="stat-foot">{foot}</span></div>
}
