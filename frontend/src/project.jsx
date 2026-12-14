// Stranica O projektu, profil prijavljenog korisnika (prikazno ime), promjena lozinke i nazivi uloga za prikaz.
import { text } from './site-text.js'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from './api.js'
import { passwordError } from './auth.jsx'
import { useAction } from './hooks.js'
import { ErrorMessage, Field } from './ui.jsx'

export const roles = () => ({ CUSTOMER: text("project.korisnik"), EMPLOYEE: text("project.djelatnik"), EDITOR: text("project.urednik"), ADMIN: text("project.administrator") })

export function AboutPage() {
  return <section className="container page narrow stack">
    <h1>{text("main.o_projektu")}</h1>
    <p className="intro">{text("project.atelje_je_studentska_aplikacija_za_online_rezerviranje")}</p>
    <p>{text("project.klijenti_mogu_odabrati_uslugu_i_frizera_provjeriti_slob")}</p>
    <p>{text("project.projekt_su_izradili_marino_kuljanac_i_tomislav_vrhoski")}</p>
    <Link className="button" to="/#rezervacija">{text("project.rezerviraj_termin")}</Link>
  </section>
}

// Profil: mijenja se samo prikazno ime (PUT /auth/me); e-mail i uloga samo se prikazuju.
export function ProfilePage({ session, setSession }) {
  const action = useAction()
  const [name, setName] = useState(session.account.displayName ?? '')
  const [saved, setSaved] = useState(false)

  function submit(event) {
    event.preventDefault()
    setSaved(false)
    action.run(async () => {
      const account = await api('/auth/me', { method: 'PUT', body: { displayName: name.trim() } })
      setSession((current) => current?.account.id === account.id ? { ...current, account } : current)
      setName(account.displayName)
      setSaved(true)
    })
  }

  return <section className="container page narrow stack">
    <h1>{text("main.moj_profil")}</h1>
    <form className="panel stack" onSubmit={submit}>
      <p>{text("project.e_mail")}<strong>{session.account.email}</strong></p>
      <p>{text("project.uloga")}<strong>{roles()[session.account.role]}</strong></p>
      <Field label={text("project.prikazno_ime")}><input name="displayName" autoComplete="nickname" value={name}
        maxLength={80} required disabled={action.pending}
        onChange={(event) => { setName(event.target.value); setSaved(false) }} /></Field>
      {['EDITOR', 'ADMIN'].includes(session.account.role) &&
        <p className="muted">{text("project.ovo_ime_prikazuje_se_uz_tvoje_objavljene_vijesti")}</p>}
      <ErrorMessage error={action.error} />
      {saved && <p className="notice" role="status">{text("project.profil_je_spremljen")}</p>}
      <button className="button" disabled={action.pending}>{text("project.spremi_profil")}</button>
    </form>
    <PasswordForm />
  </section>
}

// Promjena lozinke (PUT /auth/password). Poslužitelj zatim odjavljuje ostale sesije tog računa, a ova ostaje.
function PasswordForm() {
  const action = useAction()
  const [fieldErrors, setFieldErrors] = useState({})
  const [saved, setSaved] = useState(false)

  function submit(event) {
    event.preventDefault()
    const element = event.currentTarget
    const form = new FormData(element)
    const currentPassword = form.get('currentPassword')
    const newPassword = form.get('newPassword')
    const errors = {
      currentPassword: currentPassword ? null : text('auth.unesite_lozinku'),
      newPassword: passwordError(newPassword),
      repeatPassword: newPassword === form.get('repeatPassword') ? null : text('project.lozinke_se_ne_podudaraju'),
    }
    setFieldErrors(errors)
    setSaved(false)
    if (Object.values(errors).some(Boolean)) return
    action.run(async () => {
      await api('/auth/password', { method: 'PUT', body: { currentPassword, newPassword } })
      element.reset()
      setSaved(true)
    })
  }

  return <form className="panel stack" onSubmit={submit} noValidate>
    <h2>{text('project.promjena_lozinke')}</h2>
    <fieldset className="stack" disabled={action.pending}>
      <Field label={text('project.trenutna_lozinka')} error={fieldErrors.currentPassword}>
        <input name="currentPassword" type="password" autoComplete="current-password" required maxLength={72} /></Field>
      <Field label={text('project.nova_lozinka')} error={fieldErrors.newPassword} hint={text('auth.upotrijebite_najmanje_12_znakova')}>
        <input name="newPassword" type="password" autoComplete="new-password" required minLength={12} maxLength={72} /></Field>
      <Field label={text('project.ponovite_novu_lozinku')} error={fieldErrors.repeatPassword}>
        <input name="repeatPassword" type="password" autoComplete="new-password" required maxLength={72} /></Field>
    </fieldset>
    <p className="muted">{text('project.ostale_prijave_bit_ce_odjavljene')}</p>
    <ErrorMessage error={action.error} />
    {saved && <p className="notice" role="status">{text('project.lozinka_je_promijenjena')}</p>}
    <button className="button" disabled={action.pending}>{text('project.promijeni_lozinku')}</button>
  </form>
}
