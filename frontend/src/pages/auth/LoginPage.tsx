import { useEffect, useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../../auth/useAuth'
import { errorMessage } from '../../lib/api'
import { AuthLayout } from './AuthLayout'
import { Button } from '../../components/ui/Button'
import { Field, Input } from '../../components/ui/Input'
import { Alert } from '../../components/ui/Misc'

export default function LoginPage() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation() as { pathname: string; state?: { from?: string; notice?: string } | null }
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  // A one-off message from the page that sent us here ("Password updated — sign in…"). Kept in
  // component state, and taken off the history entry, so a refresh doesn't show it again.
  const [notice] = useState(() => (typeof location.state?.notice === 'string' ? location.state.notice : null))
  useEffect(() => {
    if (location.state?.notice) navigate(location.pathname, { replace: true, state: location.state.from ? { from: location.state.from } : null })
  }, []) // eslint-disable-line react-hooks/exhaustive-deps -- once, on arrival

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setBusy(true); setError(null)
    try {
      await login(email, password)
      navigate(location.state?.from ?? '/', { replace: true })
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout title="Sign in" subtitle="Use the email address your administrator registered.">
      <form onSubmit={submit} className="space-y-4">
        {notice && !error && <Alert tone="success">{notice}</Alert>}
        {error && <Alert>{error}</Alert>}
        <Field label="Email"><Input type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} /></Field>
        <Field label="Password"><Input type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} /></Field>
        <Button type="submit" className="w-full" loading={busy}>Sign in</Button>
        <p className="text-center text-sm text-muted">
          <Link to="/forgot-password" className="font-medium text-brand-600 hover:underline">Forgot your password?</Link>
        </p>
      </form>
    </AuthLayout>
  )
}
