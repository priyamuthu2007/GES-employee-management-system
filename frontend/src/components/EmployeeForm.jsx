import { useEffect, useState } from 'react'
import { X } from 'lucide-react'
import { Link } from 'react-router-dom'
import api from '../api'

const initialForm = (employee) => ({
  employeeId: employee?.employeeId || '',
  fullName: employee?.fullName || '',
  email: employee?.email || '',
  phone: employee?.phone || '',
  department: employee?.department || '',
  designation: employee?.designation || '',
  dateOfJoining: employee?.dateOfJoining || '',
  employmentType: employee?.employmentType || 'FULL_TIME',
  workLocation: employee?.workLocation || '',
  status: employee?.status || 'ACTIVE',
  dateOfBirth: employee?.dateOfBirth || '',
  gender: employee?.gender || '',
  address: employee?.address || '',
  emergencyContactName: employee?.emergencyContactName || '',
  emergencyContactPhone: employee?.emergencyContactPhone || '',
  reportingManager: employee?.reportingManager || '',
  previousExperience: employee?.previousExperience || '',
  technicalSkills: employee?.technicalSkills || '',
})

export default function EmployeeForm({ employee, onClose, onSave }) {
  const [form, setForm] = useState(() => initialForm(employee))
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [departments, setDepartments] = useState([])
  const [departmentsLoading, setDepartmentsLoading] = useState(true)
  const [departmentError, setDepartmentError] = useState('')
  const activeDepartments = departments.filter((department) => department.active)
  const update = (event) => setForm((value) => ({ ...value, [event.target.name]: event.target.value }))

  useEffect(() => {
    let active = true
    api.get('/departments')
      .then(({ data }) => { if (active) setDepartments(data) })
      .catch(() => { if (active) setDepartmentError('Department list could not be loaded.') })
      .finally(() => { if (active) setDepartmentsLoading(false) })
    return () => { active = false }
  }, [])

  async function submit(event) {
    event.preventDefault()
    setError('')
    setSaving(true)
    try { await onSave(form) } catch (e) { setError(e.response?.data?.message || 'Could not save this employee.') } finally { setSaving(false) }
  }

  return <div className="modal-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
    <section className="modal-card" aria-labelledby="employee-form-title">
      <div className="modal-heading"><div><p className="eyebrow">EMPLOYEE RECORD</p><h2 id="employee-form-title">{employee ? 'Edit employee' : 'Add employee'}</h2></div><button className="icon-button" onClick={onClose} aria-label="Close"><X size={20} /></button></div>
      <form onSubmit={submit}>
        <div className="form-grid">
          <label>Full name<input required name="fullName" value={form.fullName} onChange={update} placeholder="e.g. Alex Morgan" /></label>
          <label>Employee ID<input name="employeeId" value={form.employeeId} onChange={update} placeholder="Auto-generated if blank" /></label>
          <label>Email address<input required type="email" name="email" value={form.email} onChange={update} /></label>
          <label>Phone<input name="phone" value={form.phone} onChange={update} /></label>
          <label>Department<select required name="department" value={form.department} onChange={update}>
            <option value="">{departmentsLoading ? 'Loading departments…' : activeDepartments.length ? 'Select a department' : 'No active departments available'}</option>
            {form.department && !departments.some((department) => department.name === form.department && department.active) && <option value={form.department}>{form.department} (inactive)</option>}
            {activeDepartments.map((department) => <option key={department.id} value={department.name}>{department.name}</option>)}
          </select></label>
          <label>Designation<input required name="designation" value={form.designation} onChange={update} /></label>
          <label>Date of joining<input type="date" name="dateOfJoining" value={form.dateOfJoining} onChange={update} /></label>
          <label>Employment type<select name="employmentType" value={form.employmentType} onChange={update}><option value="FULL_TIME">Full time</option><option value="PART_TIME">Part time</option><option value="CONTRACT">Contract</option><option value="INTERN">Intern</option></select></label>
          <label>Work location<input name="workLocation" value={form.workLocation} onChange={update} /></label>
          <label>Employment status<select name="status" value={form.status} onChange={update}><option value="ACTIVE">Active</option><option value="INACTIVE">Inactive</option><option value="ON_LEAVE">On leave</option></select></label>
          <label>Date of birth<input type="date" name="dateOfBirth" value={form.dateOfBirth} onChange={update} /></label>
          <label>Gender<input name="gender" value={form.gender} onChange={update} /></label>
          <label>Reporting manager<input name="reportingManager" value={form.reportingManager} onChange={update} /></label>
          <label>Previous experience<input name="previousExperience" value={form.previousExperience} onChange={update} placeholder="e.g. 3 years" /></label>
          <label>Technical skills<input name="technicalSkills" value={form.technicalSkills} onChange={update} placeholder="e.g. React, Java, PostgreSQL" /></label>
          <label>Emergency contact name<input name="emergencyContactName" value={form.emergencyContactName} onChange={update} /></label>
          <label>Emergency contact phone<input name="emergencyContactPhone" value={form.emergencyContactPhone} onChange={update} /></label>
          <label className="form-wide">Residential address<textarea name="address" value={form.address} onChange={update} rows="2" /></label>
        </div>
        {departmentError && <div className="inline-error">{departmentError} <Link to="/departments">Manage departments</Link></div>}
        {!departmentError && !departmentsLoading && activeDepartments.length === 0 && <div className="form-hint">No active departments yet. <Link to="/departments">Add or reactivate a department</Link> before saving an employee.</div>}
        {error && <div className="inline-error">{error}</div>}
        <div className="modal-actions"><button type="button" className="button button-quiet" onClick={onClose}>Cancel</button><button className="button button-primary" disabled={saving}>{saving ? 'Saving…' : employee ? 'Save changes' : 'Create employee'}</button></div>
      </form>
    </section>
  </div>
}
