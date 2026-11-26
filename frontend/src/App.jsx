import { lazy, Suspense, useEffect, useState } from 'react'
import { Navigate, Route, Routes, useNavigate } from 'react-router-dom'
import api from './api'
import { AppShell } from './components/AppShell'

const Login = lazy(() => import('./pages/Login'))
const Dashboard = lazy(() => import('./pages/Dashboard'))
const Employees = lazy(() => import('./pages/Employees'))
const EmployeeProfile = lazy(() => import('./pages/EmployeeProfile'))
const AdminUsers = lazy(() => import('./pages/AdminUsers'))
const Departments = lazy(() => import('./pages/Departments'))

function PageLoading() {
  return <div className="loading-state"><div className="spinner" /> Loading page…</div>
}

export default function App() {
  const [user, setUser] = useState(() => {
    try { return JSON.parse(localStorage.getItem('employeehub_user')) } catch { return null }
  })
  const navigate = useNavigate()

  useEffect(() => {
    const handleUnauthorized = () => setUser(null)
    window.addEventListener('employeehub:logout', handleUnauthorized)
    return () => window.removeEventListener('employeehub:logout', handleUnauthorized)
  }, [])

  async function login(credentials, { signal } = {}) {
    const { data } = await api.post('/auth/login', credentials, { signal })
    localStorage.setItem('employeehub_token', data.token)
    localStorage.setItem('employeehub_user', JSON.stringify(data.user))
    setUser(data.user)
    navigate('/')
  }

  function logout() {
    localStorage.removeItem('employeehub_token')
    localStorage.removeItem('employeehub_user')
    setUser(null)
    navigate('/login')
  }

  return <Suspense fallback={<PageLoading />}>
    <Routes>
      <Route path="/login" element={user ? <Navigate to="/" replace /> : <Login onLogin={login} />} />
      <Route path="/*" element={user ? <AppShell user={user} onLogout={logout}>
        <Routes>
          <Route path="/" element={<Dashboard user={user} />} />
          <Route path="/employees" element={<Employees user={user} />} />
          <Route path="/employees/:id" element={<EmployeeProfile user={user} />} />
          <Route path="/departments" element={<Departments user={user} />} />
          <Route path="/admin/users" element={user.role === 'SUPER_ADMIN' ? <AdminUsers /> : <Navigate to="/" replace />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </AppShell> : <Navigate to="/login" replace />} />
    </Routes>
  </Suspense>
}
