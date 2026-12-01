import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from './api.js'
import { useAction } from './hooks.js'
import { ErrorMessage, Field } from './ui.jsx'

const roles = { CUSTOMER: 'Korisnik', EMPLOYEE: 'Djelatnik', EDITOR: 'Urednik', ADMIN: 'Administrator' }

export function AboutPage() {
  return <section className="container page narrow stack">
    <h1>O projektu</h1>
    <p className="intro">Atelje je studentska aplikacija za online rezerviranje frizerskih usluga.</p>
    <p>Klijenti mogu odabrati uslugu i frizera, provjeriti slobodne termine te promijeniti ili otkazati
      rezervaciju putem privatne poveznice. Salon upravlja rasporedom i objavljuje novosti.</p>
    <p>Projekt su izradili Marino Kuljanac i Tomislav Vrhoski za kolegij Napredne tehnike
      projektiranja web servisa na Tehničkom veleučilištu u Zagrebu, 2026./2027.</p>
    <Link className="button" to="/#rezervacija">Rezerviraj termin</Link>
  </section>
}

export function ProfilePage({ session, setSession }) {
  const action = useAction()
  const [name, setName] = useState(session.account.displayName ?? '')
  const [saved, setSaved] = useState(false)

  function submit(event) {
    event.preventDefault()
    setSaved(false)
    action.run(async () => {
      const account = await api('/auth/me', { method: 'PUT', auth: session.auth, body: { displayName: name.trim() } })
      setSession((current) => current?.auth === session.auth ? { ...current, account } : current)
      setName(account.displayName)
      setSaved(true)
    })
  }

  return <section className="container page narrow stack">
    <h1>Moj profil</h1>
    <form className="panel stack" onSubmit={submit}>
      <p>E-mail <strong>{session.account.email}</strong></p>
      <p>Uloga <strong>{roles[session.account.role]}</strong></p>
      <Field label="Prikazno ime"><input name="displayName" autoComplete="nickname" value={name}
        maxLength={80} required disabled={action.pending}
        onChange={(event) => { setName(event.target.value); setSaved(false) }} /></Field>
      {['EDITOR', 'ADMIN'].includes(session.account.role) &&
        <p className="muted">Ovo ime prikazuje se uz tvoje objavljene vijesti.</p>}
      <ErrorMessage error={action.error} />
      {saved && <p className="notice" role="status">Profil je spremljen.</p>}
      <button className="button" disabled={action.pending}>Spremi profil</button>
    </form>
  </section>
}
