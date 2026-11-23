import { useEffect, useState } from 'react'
import { ArrowLeft, BriefcaseBusiness, CalendarDays, Check, FileText, Mail, Pencil, Phone, Plus, UserRound, X, Camera } from 'lucide-react'
import { Link, useParams } from 'react-router-dom'
import api from '../api'
import Avatar from '../components/Avatar'
import StatusBadge from '../components/StatusBadge'
import EmployeeForm from '../components/EmployeeForm'

const fmt = (value) => value ? new Date(`${value}T00:00:00`).toLocaleDateString(undefined, { year: 'numeric', month: 'long', day: 'numeric' }) : '—'

export default function EmployeeProfile({ user }) {
  const { id } = useParams()
  const [employee, setEmployee] = useState(null)
  const [error, setError] = useState('')
  const [editing, setEditing] = useState(false)
  const [tab, setTab] = useState('Overview')
  const [activity, setActivity] = useState([])
  const [activityError, setActivityError] = useState('')
  const [photoError, setPhotoError] = useState('')
  const canEdit = ['SUPER_ADMIN', 'HR_ADMIN'].includes(user.role)
  async function load() { try { const { data } = await api.get(`/employees/${id}`); setEmployee(data); setError('') } catch { setError('This employee could not be found or you do not have permission to view this profile.') } }
  useEffect(() => { load() }, [id])
  useEffect(() => {
    if (tab !== 'Activity history') return
    api.get(`/employees/${id}/activity`).then(({ data }) => { setActivity(data); setActivityError('') })
      .catch(() => setActivityError('Activity history could not be loaded.'))
  }, [tab, id])
  async function save(form) { await api.put(`/employees/${id}`, form); setEditing(false); await load() }
  async function uploadPhoto(file) {
    if (!file) return
    const form = new FormData(); form.append('file', file)
    try { await api.put(`/employees/${id}/photo`, form); setPhotoError(''); await load() }
    catch (e) { setPhotoError(e.response?.data?.message || 'Could not upload this photograph.') }
  }
  if (error) return <div className="page-error"><Link to="/employees" className="back-link"><ArrowLeft size={16} /> Back to directory</Link><p>{error}</p></div>
  if (!employee) return <div className="loading-state"><div className="spinner" /> Loading profile…</div>
  const tabs = ['Overview', 'Personal information', 'Professional information', 'Education & documents', 'Employment history', 'Activity history']
  return <div className="profile-page">
    <Link to="/employees" className="back-link"><ArrowLeft size={16} /> Back to employees</Link>
    <section className="profile-hero"><div className="profile-identity"><div className="profile-photo-wrap"><Avatar name={employee.fullName} photoUrl={employee.photoUrl} size="xl" />{canEdit && <label className="photo-upload" title="Update photograph"><Camera size={13} /><input type="file" accept=".jpg,.jpeg,.png,image/jpeg,image/png" onChange={(e) => uploadPhoto(e.target.files?.[0])} /></label>}</div><div><div className="profile-name-row"><h1>{employee.fullName}</h1><StatusBadge status={employee.status} /></div><p>{employee.designation || 'Employee'} <span>·</span> {employee.department || 'Unassigned'}</p><div className="profile-meta"><span><UserRound size={14} /> {employee.employeeId}</span><span><Mail size={14} /> {employee.email}</span></div>{photoError && <span className="upload-message">{photoError}</span>}</div></div>{canEdit && <button className="button button-outline" onClick={() => setEditing(true)}><Pencil size={15} /> Edit profile</button>}</section>
    <div className="profile-tabs">{tabs.map((item) => <button key={item} className={tab === item ? 'active' : ''} onClick={() => setTab(item)}>{item}</button>)}</div>
    {(tab === 'Overview' || tab === 'Personal information') && <div className="profile-grid">
      <section className="panel profile-section"><div className="section-title"><span className="section-icon lavender"><UserRound size={17} /></span><div><h2>Personal information</h2><p>Personal and contact details</p></div></div><div className="detail-grid"><Detail label="Full name" value={employee.fullName} /><Detail label="Email address" value={employee.email} /><Detail label="Phone number" value={employee.phone} /><Detail label="Date of birth" value={fmt(employee.dateOfBirth)} /><Detail label="Gender" value={employee.gender} /><Detail label="Residential address" value={employee.address} wide /></div></section>
      <section className="panel profile-section"><div className="section-title"><span className="section-icon mint"><BriefcaseBusiness size={17} /></span><div><h2>Professional information</h2><p>Role and employment details</p></div></div><div className="detail-grid"><Detail label="Department" value={employee.department} /><Detail label="Designation" value={employee.designation} /><Detail label="Date of joining" value={fmt(employee.dateOfJoining)} /><Detail label="Employment type" value={employee.employmentType?.replaceAll('_', ' ')} /><Detail label="Work location" value={employee.workLocation} /><Detail label="Reporting manager" value={employee.reportingManager} /><Detail label="Previous experience" value={employee.previousExperience} /><Detail label="Technical skills" value={employee.technicalSkills} wide /></div></section>
      <section className="panel profile-section contact-card"><div className="section-title"><span className="section-icon peach"><Phone size={17} /></span><div><h2>Emergency contact</h2><p>For urgent situations</p></div></div><div className="detail-grid"><Detail label="Contact name" value={employee.emergencyContactName} /><Detail label="Phone number" value={employee.emergencyContactPhone} /></div></section>
    </div>}
    {tab === 'Professional information' && <section className="panel profile-section"><div className="section-title"><span className="section-icon mint"><BriefcaseBusiness size={17} /></span><div><h2>Professional information</h2><p>Role and employment details</p></div></div><div className="detail-grid"><Detail label="Department" value={employee.department} /><Detail label="Designation" value={employee.designation} /><Detail label="Date of joining" value={fmt(employee.dateOfJoining)} /><Detail label="Employment type" value={employee.employmentType?.replaceAll('_', ' ')} /><Detail label="Work location" value={employee.workLocation} /><Detail label="Reporting manager" value={employee.reportingManager} /><Detail label="Previous experience" value={employee.previousExperience} /><Detail label="Technical skills" value={employee.technicalSkills} wide /></div></section>}
    {tab === 'Employment history' && <EmploymentHistory employee={employee} canEdit={canEdit} reload={load} />}
    {tab === 'Education & documents' && <Education employee={employee} canEdit={canEdit} isSuperAdmin={user.role === 'SUPER_ADMIN'} reload={load} />}
    {tab === 'Activity history' && <section className="panel profile-section activity-panel"><div className="section-title"><span className="section-icon lavender"><CalendarDays size={17} /></span><div><h2>Activity history</h2><p>Recent changes to this employee profile</p></div></div>{activityError ? <div className="inline-error">{activityError}</div> : activity.length ? activity.map((event) => <div className="activity-event" key={event.id}><i /><div><strong>{event.summary}</strong><span>{event.actor} · {new Date(event.occurredAt).toLocaleString()}</span></div></div>) : <div className="empty-qualifications">No activity recorded yet.</div>}</section>}
    <div className="profile-footnote"><CalendarDays size={14} /> Profile last updated {fmt(employee.updatedAt?.slice(0, 10) || employee.dateOfJoining)}</div>
    {editing && <EmployeeForm employee={employee} onClose={() => setEditing(false)} onSave={save} />}
  </div>
}

function Detail({ label, value, wide }) { return <div className={`detail-item ${wide ? 'detail-wide' : ''}`}><span>{label}</span><strong>{value || '—'}</strong></div> }

function EmploymentHistory({ employee, canEdit, reload }) {
  const [form, setForm] = useState({ designation: '', department: '', startDate: '', endDate: '', notes: '' })
  const [error, setError] = useState('')
  async function submit(event) {
    event.preventDefault()
    setError('')
    try {
      await api.post(`/employees/${employee.id}/employment-history`, { ...form, endDate: form.endDate || null })
      setForm({ designation: '', department: '', startDate: '', endDate: '', notes: '' })
      await reload()
    } catch (e) { setError(e.response?.data?.message || 'Could not add employment history.') }
  }
  return <section className="panel profile-section employment-history"><div className="section-title"><span className="section-icon lavender"><BriefcaseBusiness size={17} /></span><div><h2>Employment history</h2><p>Previous roles and internal transitions</p></div></div>{employee.employmentHistory?.length ? employee.employmentHistory.map((record) => <div className="employment-record" key={record.id}><i /><div><strong>{record.designation}</strong><span>{record.department || 'Department not specified'}</span><small>{fmt(record.startDate)} – {record.endDate ? fmt(record.endDate) : 'Present'}</small>{record.notes && <p>{record.notes}</p>}</div></div>) : <div className="empty-qualifications">No employment history has been recorded.</div>}
    {canEdit && <form className="upload-form" onSubmit={submit}><h3><Plus size={16} /> Add a role record</h3><label>Designation<input required value={form.designation} onChange={(e) => setForm({ ...form, designation: e.target.value })} /></label><label>Department<input value={form.department} onChange={(e) => setForm({ ...form, department: e.target.value })} /></label><label>Start date<input type="date" required value={form.startDate} onChange={(e) => setForm({ ...form, startDate: e.target.value })} /></label><label>End date (leave blank for current)<input type="date" value={form.endDate} onChange={(e) => setForm({ ...form, endDate: e.target.value })} /></label><label>Notes<input value={form.notes} onChange={(e) => setForm({ ...form, notes: e.target.value })} maxLength="1000" /></label><button className="button button-primary button-small">Add to history</button>{error && <div className="inline-error">{error}</div>}</form>}
  </section>
}

function Education({ employee, canEdit, isSuperAdmin, reload }) {
  const [file, setFile] = useState(null)
  const [name, setName] = useState('')
  const [category, setCategory] = useState('OTHER')
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const [filter, setFilter] = useState('ALL')
  const [qualification, setQualification] = useState({ qualification: '', institution: '', university: '', graduationYear: '', grade: '' })
  const [certificateQualificationId, setCertificateQualificationId] = useState('')
  const [preview, setPreview] = useState(null)
  const visibleDocuments = employee.documents?.filter((doc) => filter === 'ALL' || doc.category === filter) || []
  async function upload(event) {
    event.preventDefault()
    if (!file) return
    const form = new FormData()
    form.append('file', file)
    form.append('name', name || file.name)
    form.append('category', category)
    if (issueDate) form.append('issueDate', issueDate)
    if (expiryDate) form.append('expiryDate', expiryDate)
    if (certificateQualificationId) form.append('qualificationId', certificateQualificationId)
    setBusy(true); setMessage('')
    try { await api.post(`/employees/${employee.id}/documents`, form); setFile(null); setName(''); setCertificateQualificationId(''); setMessage('Document uploaded.'); await reload() }
    catch (e) { setMessage(e.response?.data?.message || 'Upload failed. Please check the file and try again.') }
    finally { setBusy(false) }
  }
  async function download(document) {
    try {
      const { data } = await api.get(`/documents/${document.id}/download`, { responseType: 'blob' })
      const url = URL.createObjectURL(data); const link = window.document.createElement('a'); link.href = url; link.download = document.name; link.click(); window.setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch { setMessage('Document download failed.') }
  }
  const [issueDate, setIssueDate] = useState('')
  const [expiryDate, setExpiryDate] = useState('')
  async function addQualification(event) {
    event.preventDefault()
    try {
      await api.post(`/employees/${employee.id}/qualifications`, { ...qualification, graduationYear: qualification.graduationYear ? Number(qualification.graduationYear) : null })
      setQualification({ qualification: '', institution: '', university: '', graduationYear: '', grade: '' })
      await reload()
    } catch (e) { setMessage(e.response?.data?.message || 'Could not add qualification.') }
  }
  async function setAuthorization(document, authorized) {
    try {
      await api.put(`/documents/${document.id}/verification`, null, { params: { status: document.verificationStatus, viewerDownloadAllowed: authorized } })
      await reload()
    } catch { setMessage('Could not update document authorization.') }
  }
  async function verify(document) {
    try {
      await api.put(`/documents/${document.id}/verification`, null, { params: { status: 'VERIFIED', viewerDownloadAllowed: document.viewerDownloadAllowed } })
      await reload()
    } catch { setMessage('Could not verify this document.') }
  }
  async function replace(document, selectedFile) {
    if (!selectedFile) return
    const form = new FormData(); form.append('file', selectedFile)
    try { await api.put(`/documents/${document.id}/replace`, form); setMessage('Document replaced.'); await reload() }
    catch (e) { setMessage(e.response?.data?.message || 'Could not replace the document.') }
  }
  async function remove(document) {
    if (!window.confirm(`Remove "${document.name}" from the active profile? The file will be retained.`)) return
    try { await api.delete(`/documents/${document.id}`); setMessage('Document removed and retained.'); await reload() }
    catch { setMessage('Could not remove this document.') }
  }
  async function openPreview(document) {
    try {
      const { data } = await api.get(`/documents/${document.id}/download`, { responseType: 'blob' })
      setPreview({ name: document.name, type: document.fileType, url: URL.createObjectURL(data) })
    } catch { setMessage('Preview is unavailable or download has not been authorized.') }
  }
  function closePreview() { if (preview) URL.revokeObjectURL(preview.url); setPreview(null) }
  return <div className="education-layout"><section className="panel profile-section"><div className="section-title"><span className="section-icon lavender"><FileText size={17} /></span><div><h2>Qualifications</h2><p>Educational background</p></div></div>{employee.qualifications?.length ? employee.qualifications.map((q) => {
      const linkedCertificates = employee.documents?.filter((doc) => doc.qualificationId === q.id) || []
      return <div className="qualification" key={q.id}><div className="qualification-mark"><FileText size={16} /></div><div><strong>{q.qualification}</strong><span>{[q.institution, q.university].filter(Boolean).join(' · ')}</span>{linkedCertificates.map((certificate) => <small className="linked-certificate" key={certificate.id}>Certificate: {certificate.name}</small>)}</div><small>{q.graduationYear || ''}</small></div>
    }) : <div className="empty-qualifications">No qualifications have been added to this profile.</div>}
      {canEdit && <form className="upload-form" onSubmit={addQualification}><h3><Plus size={16} /> Add a qualification</h3><label>Qualification<input required value={qualification.qualification} onChange={(e) => setQualification({ ...qualification, qualification: e.target.value })} /></label><label>Institution<input value={qualification.institution} onChange={(e) => setQualification({ ...qualification, institution: e.target.value })} /></label><label>University<input value={qualification.university} onChange={(e) => setQualification({ ...qualification, university: e.target.value })} /></label><label>Graduation year<input type="number" min="1950" max="2100" value={qualification.graduationYear} onChange={(e) => setQualification({ ...qualification, graduationYear: e.target.value })} /></label><label>Grade / CGPA<input value={qualification.grade} onChange={(e) => setQualification({ ...qualification, grade: e.target.value })} /></label><button className="button button-primary button-small">Save qualification</button></form>}
    </section>
    <section className="panel profile-section"><div className="section-title"><span className="section-icon peach"><FileText size={17} /></span><div><h2>Documents</h2><p>Employee certificates and files</p></div></div><select className="document-filter" value={filter} onChange={(e) => setFilter(e.target.value)}><option value="ALL">All categories</option>{['TENTH_CERTIFICATE','TWELFTH_CERTIFICATE','UNDERGRADUATE','POSTGRADUATE','TECHNICAL','PROFESSIONAL','EXPERIENCE_LETTER','TRAINING','IDENTITY','OTHER'].map((value) => <option key={value} value={value}>{value.replaceAll('_', ' ')}</option>)}</select>{visibleDocuments.length ? visibleDocuments.map((doc) => <div className="document-row" key={doc.id}><FileText size={17} /><div><strong>{doc.name}</strong><span>{doc.category?.replaceAll('_', ' ')} · {doc.fileType?.toUpperCase()} · {doc.verificationStatus?.replaceAll('_', ' ')}</span></div>{(userCanDownload(doc) || canEdit) && <button className="button button-quiet button-small" onClick={() => openPreview(doc)}>Preview</button>}{(userCanDownload(doc) || canEdit) && <button className="button button-quiet button-small" onClick={() => download(doc)}>Download</button>}{canEdit && doc.verificationStatus !== 'VERIFIED' && <button className="button button-quiet button-small" title="Mark verified" onClick={() => verify(doc)}><Check size={14} /></button>}{canEdit && <button className="button button-quiet button-small" title={doc.viewerDownloadAllowed ? 'Revoke viewer download' : 'Authorize viewer download'} onClick={() => setAuthorization(doc, !doc.viewerDownloadAllowed)}>{doc.viewerDownloadAllowed ? 'Revoke access' : 'Allow viewer'}</button>}{isSuperAdmin && <button className="button button-quiet button-small" title="Remove and retain file" onClick={() => remove(doc)}><X size={14} /></button>}{canEdit && <label className="replace-label">Replace<input type="file" accept=".pdf,.jpg,.jpeg,.png" onChange={(e) => replace(doc, e.target.files?.[0])} /></label>}</div>) : <div className="empty-qualifications">No documents in this category.</div>}
      {canEdit && <form className="upload-form" onSubmit={upload}><h3><Plus size={16} /> Add a document</h3><label>Document name<input value={name} onChange={(e) => setName(e.target.value)} placeholder="Optional; defaults to file name" /></label><label>Category<select value={category} onChange={(e) => setCategory(e.target.value)}>{['TENTH_CERTIFICATE','TWELFTH_CERTIFICATE','UNDERGRADUATE','POSTGRADUATE','TECHNICAL','PROFESSIONAL','EXPERIENCE_LETTER','TRAINING','IDENTITY','OTHER'].map((value) => <option key={value} value={value}>{value.replaceAll('_', ' ')}</option>)}</select></label><label>Qualification<select value={certificateQualificationId} onChange={(e) => setCertificateQualificationId(e.target.value)}><option value="">No qualification / general certificate</option>{employee.qualifications?.map((q) => <option key={q.id} value={q.id}>{q.qualification}{q.institution ? ` — ${q.institution}` : ''}</option>)}</select></label><label>Issue date<input type="date" value={issueDate} onChange={(e) => setIssueDate(e.target.value)} /></label><label>Expiry date<input type="date" value={expiryDate} onChange={(e) => setExpiryDate(e.target.value)} /></label><label className="file-picker">PDF or image (max 10 MB)<input type="file" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" onChange={(e) => setFile(e.target.files?.[0] || null)} required /></label><button className="button button-primary button-small" disabled={busy}>{busy ? 'Uploading…' : 'Upload file'}</button>{message && <span className="upload-message">{message}</span>}</form>}
    </section>
    {preview && <div className="modal-backdrop" onMouseDown={(e) => e.target === e.currentTarget && closePreview()}><section className="preview-modal"><div className="preview-heading"><strong>{preview.name}</strong><button className="icon-button" onClick={closePreview} aria-label="Close preview"><X size={19} /></button></div>{preview.type === 'pdf' ? <iframe title={preview.name} src={preview.url} /> : <img alt={preview.name} src={preview.url} />}</section></div>}
    </div>
}

function userCanDownload(document) { return document.viewerDownloadAllowed }
