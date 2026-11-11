import { Link, Navigate } from 'react-router-dom'
import { api, basicAuth } from './api.js'
import { useAction } from './hooks.js'
import { ErrorMessage, Field } from './ui.jsx'

export function AuthPage({ register, session, setSession }) {
  const action = useAction()
  if (session) {
    const destinations = { ADMIN: '/admin', EDITOR: '/cms' }
    return <Navigate to={destinations[session.account.role] || '/'} replace />
  }

  function submit(event) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const email = form.get('email').trim()
    const password = form.get('password')
    action.run(async () => {
      if (register) {
        if (new TextEncoder().encode(password).length > 72) {
          throw new Error('Lozinka smije imati najviše 72 bajta.')
        }
        await api('/auth/register', { method: 'POST', body: { email, password } })
      }
      const auth = basicAuth(email, password)
      const account = await api('/auth/me', { auth })
      setSession({ auth, account })
    })
  }

  return <div className="container page narrow">
    <h1>{register ? 'Registracija' : 'Prijava'}</h1>
    <form className="panel stack" onSubmit={submit}>
      <Field label="E-mail"><input name="email" type="email" autoComplete="username" required maxLength={254} /></Field>
      <Field label="Lozinka"><input name="password" type="password" required maxLength={72}
        minLength={register ? 12 : undefined} autoComplete={register ? 'new-password' : 'current-password'} /></Field>
      {register && <p className="muted">Upotrijebite najmanje 12 znakova.</p>}
      <ErrorMessage error={action.error} />
      <button className="button" disabled={action.pending}>{register ? 'Izradi račun' : 'Prijavi se'}</button>
      {register ? <p>Imate račun? <Link to="/prijava">Prijavite se</Link>.</p>
        : <p>Prvi put ovdje? <Link to="/registracija">Registrirajte se</Link>.</p>}
    </form>
  </div>
}
