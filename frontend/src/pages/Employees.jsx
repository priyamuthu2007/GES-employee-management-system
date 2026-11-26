import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { ArrowRight, ChevronLeft, ChevronRight, Plus, Search, Users } from 'lucide-react'
import api from '../api'
import Avatar from '../components/Avatar'
import StatusBadge from '../components/StatusBadge'
import EmployeeForm from '../components/EmployeeForm'

export default function Employees({ user }) {
  const [params, setParams] = useSearchParams()
  const [query, setQuery] = useState(params.get('q') || '')
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const [showForm, setShowForm] = useState(false)
  const [page, setPage] = useState(0)
  const [departments, setDepartments] = useState([])
  const [departmentError, setDepartmentError] = useState('')
  const selectedDepartment = params.get('department') || ''
  const canEdit = ['SUPER_ADMIN', 'HR_ADMIN'].includes(user.role)
  useEffect(() => {
    let active = true
    api.get('/employees', { params: { q: params.get('q') || '', department: selectedDepartment, page, size: 12, sort: 'fullName,asc' } })
      .then(({ data }) => { if (active) { setResult(data); setError('') } })
      .catch(() => { if (active) setError('Employee directory could not be loaded.') })
    return () => { active = false }
  }, [params, page, selectedDepartment])
  useEffect(() => {
    let active = true
    api.get('/departments')
      .then(({ data }) => { if (active) { setDepartments(data); setDepartmentError('') } })
      .catch(() => { if (active) setDepartmentError('Department filters could not be loaded.') })
    return () => { active = false }
  }, [])
  function search(event) {
    event.preventDefault()
    setPage(0)
    const next = {}
    if (query) next.q = query
    if (selectedDepartment) next.department = selectedDepartment
    setParams(next)
  }
  function filterDepartment(department) {
    setPage(0)
    const next = {}
    if (params.get('q')) next.q = params.get('q')
    if (department) next.department = department
    setParams(next)
  }
  async function save(form) {
    await api.post('/employees', form)
    setShowForm(false)
    const { data } = await api.get('/employees', { params: { q: params.get('q') || '', department: selectedDepartment, page, size: 12, sort: 'fullName,asc' } })
    setResult(data)
  }
  const pageCount = result?.totalPages || 0
  return <div className="directory-page">
    <div className="page-heading"><div><p className="eyebrow">PEOPLE DIRECTORY</p><h1>Employees<span className="heading-period">.</span></h1><p className="heading-subtitle">Find and manage your company’s people.</p></div>{canEdit && <button className="button button-primary" onClick={() => setShowForm(true)}><Plus size={17} /> Add employee</button>}</div>
    <section className="directory-toolbar"><div className="directory-filters"><form className="directory-search" onSubmit={search}><Search size={18} /><input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search name, ID, email, department or designation..." /><button className="button button-primary button-small">Search</button></form>    <select className="department-filter" aria-label="Filter by department" value={selectedDepartment} onChange={(e) => filterDepartment(e.target.value)}><option value="">All departments</option>{departments.filter((department) => department.active).map((department) => <option key={department.id} value={department.name}>{department.name}</option>)}</select></div><div className="result-count">{result ? `${result.totalElements} ${result.totalElements === 1 ? 'employee' : 'employees'}` : 'Loading...'}</div></section>
    {departmentError && <div className="form-hint">{departmentError}</div>}
    {error ? <div className="page-error">{error}<button className="button button-quiet" onClick={() => setParams((p) => new URLSearchParams(p))}>Retry</button></div> : !result ? <div className="loading-state"><div className="spinner" /> Loading employees…</div> : result.content.length ? <section className="panel directory-panel"><div className="table-wrap"><table className="directory-table"><thead><tr><th>EMPLOYEE</th><th>DEPARTMENT</th><th>DESIGNATION</th><th>EMPLOYMENT</th><th>STATUS</th><th /></tr></thead><tbody>{result.content.map((employee) => <tr key={employee.id}><td><Link to={`/employees/${employee.id}`} className="employee-cell"><Avatar name={employee.fullName} photoUrl={employee.photoUrl} size="sm" /><span><strong>{employee.fullName}</strong><small>{employee.employeeId} · {employee.email}</small></span></Link></td><td>{employee.department || '—'}</td><td>{employee.designation || '—'}</td><td>{employee.employmentType?.replaceAll('_', ' ') || '—'}</td><td><StatusBadge status={employee.status} /></td><td><Link className="view-link" to={`/employees/${employee.id}`}>View <ArrowRight size={14} /></Link></td></tr>)}</tbody></table></div>
      <div className="pagination"><span>Showing {result.totalElements ? page * result.size + 1 : 0}–{Math.min((page + 1) * result.size, result.totalElements)} of {result.totalElements}</span><div><button disabled={page <= 0} onClick={() => setPage((p) => p - 1)} aria-label="Previous page"><ChevronLeft size={17} /></button><span>Page {page + 1} of {Math.max(pageCount, 1)}</span><button disabled={page + 1 >= pageCount} onClick={() => setPage((p) => p + 1)} aria-label="Next page"><ChevronRight size={17} /></button></div></div>
    </section> : <div className="panel empty-directory"><div className="empty-icon"><Users size={21} /></div><h2>No employees found</h2><p>{params.get('q') ? `No matches for “${params.get('q')}”. Try a different name, ID or department.` : 'There are no employee records yet.'}</p>{canEdit && !params.get('q') && <button className="button button-primary" onClick={() => setShowForm(true)}><Plus size={16} /> Add employee</button>}</div>}
    {showForm && <EmployeeForm onClose={() => setShowForm(false)} onSave={save} />}
  </div>
}
