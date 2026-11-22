import { useState } from 'react'
import { ArrowRight, Building2, LockKeyhole, Mail } from 'lucide-react'

export default function Login({ onLogin }) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  async function submit(event) {
    event.preventDefault()
    setLoading(true)
    setError('')
    try { await onLogin({ email, password }) } catch (e) { setError(e.response?.data?.message || 'Sign in failed. Check your email and password.') } finally { setLoading(false) }
  }
  return <div className="login-page">
    <div className="login-art">
      <div className="login-brand"><span className="brand-mark"><Building2 size={20} /></span> employee<span>hub</span></div>
      <div className="art-content"><div className="art-pill"><i /> PEOPLE OPERATIONS, SIMPLIFIED</div><h1>Better teams<br />start with <em>knowing</em><br />your people.</h1><p>A clear, connected view of your most important asset — your people.</p></div>
      <div className="art-bottom">BUILT FOR PEOPLE, POWERED BY CLARITY <span>© 2026 EmployeeHub</span></div>
      <div className="art-orb orb-one" /><div className="art-orb orb-two" />
    </div>
    <div className="login-panel">
      <div className="login-form-wrap"><div className="mobile-login-brand"><Building2 size={18} /> EmployeeHub</div><div className="login-kicker">WELCOME BACK</div><h2>Sign in to your account</h2><p className="login-subtitle">Enter your credentials to access your workspace.</p>
        <form onSubmit={submit} className="login-form">
          <label>Email address<div className="input-icon"><Mail size={17} /><input type="email" autoComplete="username" required value={email} onChange={(e) => setEmail(e.target.value)} placeholder="you@company.com" /></div></label>
          <label>Password<div className="input-icon"><LockKeyhole size={17} /><input type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} placeholder="Enter your password" /></div></label>
          {error && <div className="inline-error">{error}</div>}
          <button className="button button-primary login-submit" disabled={loading}>{loading ? 'Signing in…' : <>Sign in <ArrowRight size={17} /></>}</button>
        </form><div className="login-secure"><LockKeyhole size={14} /> Your connection is secure and encrypted</div>
      </div><div className="login-footer">Need access? Contact your system administrator.</div>
    </div>
  </div>
}
