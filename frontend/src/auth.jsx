// Prijava i registracija (ista komponenta, prop register) te provjera lozinke koju koristi i promjena lozinke.
import { text } from './site-text.js'
import { useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { api } from './api.js'
import { useAction } from './hooks.js'
import { ErrorMessage, Field } from './ui.jsx'

const emailPattern = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

// Mirrors the server rules so mistakes are shown next to the field; the server still validates everything.
export function passwordError(password, { requireLength = true } = {}) {
  if (!password) return text('auth.unesite_lozinku')
  if (requireLength && password.length < 12) return text('auth.lozinka_mora_imati_najmanje_12_znakova')
  if (new TextEncoder().encode(password).length > 72) return text('auth.lozinka_smije_imati_najvise_72_bajta')
  return null
}

// Stranica za prijavu ili registraciju. Polja se provjeravaju prije slanja (noValidate isključuje oblačiće
// preglednika), a uspješna registracija odmah i prijavljuje korisnika. Već prijavljenog korisnika
// preusmjerava: administratora u /admin, urednika u /cms, a ostale na početnu stranicu.
export function AuthPage({ register, session, setSession }) {
  const action = useAction()
  const [fieldErrors, setFieldErrors] = useState({})
  if (session) {
    const destinations = { ADMIN: '/admin', EDITOR: '/cms' }
    return <Navigate to={destinations[session.account.role] || '/'} replace />
  }

  function submit(event) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const email = form.get('email').trim()
    const password = form.get('password')
    const errors = {
      email: emailPattern.test(email) ? null : text('auth.unesite_valjanu_e_mail_adresu'),
      password: passwordError(password, { requireLength: register }),
    }
    setFieldErrors(errors)
    if (errors.email || errors.password) return
    action.run(async () => {
      try {
        if (register) await api('/auth/register', { method: 'POST', body: { email, password } })
        const account = await api('/auth/login', { method: 'POST', body: { email, password } })
        setSession({ account })
      } catch (error) {
        if (register && error.status === 409) setFieldErrors({ email: error.message })
        throw error
      }
    })
  }

  return <div className="container page narrow">
    <h1>{register ? text("auth.registracija") : text("auth.prijava")}</h1>
    <form className="panel stack" onSubmit={submit} noValidate>
      <Field label={text("auth.e_mail")} error={fieldErrors.email}>
        <input name="email" type="email" autoComplete="username" required maxLength={254} /></Field>
      <Field label={text("auth.lozinka")} error={fieldErrors.password}
        hint={register ? text("auth.upotrijebite_najmanje_12_znakova") : undefined}>
        <input name="password" type="password" required maxLength={72}
          minLength={register ? 12 : undefined} autoComplete={register ? 'new-password' : 'current-password'} /></Field>
      <ErrorMessage error={action.error} />
      <button className="button" disabled={action.pending}>{register ? text("auth.izradi_racun") : text("auth.prijavi_se")}</button>
      {register ? <p>{text("auth.imate_racun")}<Link to="/prijava">{text("auth.prijavite_se")}</Link>.</p>
        : <p>{text("auth.prvi_put_ovdje")}<Link to="/registracija">{text("auth.registrirajte_se")}</Link>.</p>}
    </form>
  </div>
}
