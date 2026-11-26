import { useEffect, useState } from 'react'
import { Building2, Pencil, Plus, RotateCcw, Trash2, Users, X } from 'lucide-react'
import { Link } from 'react-router-dom'
import api from '../api'

export default function Departments({ user }) {
  const [departments, setDepartments] = useState([])
  const [name, setName] = useState('')
  const [editingId, setEditingId] = useState(null)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const canEdit = ['SUPER_ADMIN', 'HR_ADMIN'].includes(user.role)

  async function load() {
    try {
      const { data } = await api.get('/departments')
      setDepartments(data)
      setError('')
    } catch {
      setError('Departments could not be loaded.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { load() }, [])

  function startEdit(department) {
    setEditingId(department.id)
    setName(department.name)
    setError('')
    setNotice('')
  }

  function resetForm() {
    setEditingId(null)
    setName('')
  }

  async function submit(event) {
    event.preventDefault()
    setBusy(true)
    setError('')
    setNotice('')
    try {
      if (editingId) await api.put(`/departments/${editingId}`, { name })
      else await api.post('/departments', { name })
      setNotice(editingId ? 'Department updated.' : 'Department created.')
      resetForm()
      await load()
    } catch (e) {
      setError(e.response?.data?.message || 'Could not save this department.')
    } finally {
      setBusy(false)
    }
  }

  async function remove(department) {
    if (!window.confirm(`Deactivate the ${department.name} department? Employees assigned to it will remain in the department until reassigned.`)) return
    setError('')
    setNotice('')
    try {
      await api.put(`/departments/${department.id}/activation`, null, { params: { active: false } })
      setNotice('Department deactivated.')
      await load()
    } catch (e) {
      setError(e.response?.data?.message || 'Could not deactivate this department.')
    }
  }

  async function setActivation(department) {
    setError('')
    setNotice('')
    try {
      await api.put(`/departments/${department.id}/activation`, null, { params: { active: !department.active } })
      setNotice(department.active ? 'Department deactivated.' : 'Department reactivated.')
      await load()
    } catch (e) {
      setError(e.response?.data?.message || 'Could not update this department.')
    }
  }

  return <div className="departments-page">
    <div className="page-heading"><div><p className="eyebrow">ORGANIZATION</p><h1>Departments<span className="heading-period">.</span></h1><p className="heading-subtitle">Manage teams and see their employee counts.</p></div></div>
    <div className="department-management-grid">
      {canEdit && <section className="panel profile-section">
        <div className="section-title"><span className="section-icon lavender"><Building2 size={17} /></span><div><h2>{editingId ? 'Edit department' : 'Add a department'}</h2><p>{editingId ? 'Renaming updates assigned employee records.' : 'Create a department before assigning employees.'}</p></div></div>
        <form className="upload-form department-form" onSubmit={submit}>
          <label>Department name<input required maxLength="255" value={name} onChange={(event) => setName(event.target.value)} /></label>
          <div className="department-form-actions"><button className="button button-primary" disabled={busy}>{busy ? 'Saving…' : editingId ? 'Save changes' : <><Plus size={15} /> Add department</>}</button>{editingId && <button type="button" className="button button-quiet" onClick={resetForm}><X size={15} /> Cancel</button>}</div>
          {error && <div className="inline-error">{error}</div>}
          {notice && <span className="upload-message">{notice}</span>}
        </form>
      </section>}
      <section className="panel department-list-panel">
        <div className="section-title"><span className="section-icon mint"><Users size={17} /></span><div><h2>All departments</h2><p>{departments.length} {departments.length === 1 ? 'department' : 'departments'}</p></div></div>
        {error && !canEdit && <div className="page-error">{error}</div>}
        {loading ? <div className="loading-state"><div className="spinner" /> Loading departments…</div> : departments.length ? <div className="department-list">{departments.map((department) => <div className={`department-row ${department.active ? '' : 'department-inactive'}`} key={department.id}>
          <div className="department-row-icon"><Building2 size={17} /></div>
          <div className="department-row-name"><strong>{department.name}</strong><span>{department.active ? 'Active' : 'Inactive'} · {department.employeeCount} {department.employeeCount === 1 ? 'employee' : 'employees'}</span></div>
          <Link className="button button-quiet button-small" to={`/employees?department=${encodeURIComponent(department.name)}`}>View employees</Link>
          {canEdit && <button className="icon-button" title="Edit department" aria-label={`Edit ${department.name}`} onClick={() => startEdit(department)}><Pencil size={15} /></button>}
          {canEdit && <button className="icon-button" title={department.active ? 'Deactivate department' : 'Reactivate department'} aria-label={`${department.active ? 'Deactivate' : 'Reactivate'} ${department.name}`} onClick={() => department.active ? remove(department) : setActivation(department)}>{department.active ? <Trash2 size={15} /> : <RotateCcw size={15} />}</button>}
        </div>)}</div> : <div className="empty-qualifications">No departments yet. Add one to start assigning employees.</div>}
      </section>
    </div>
  </div>
}
