// Javni dio rezervacija: početna stranica (usluge, frizeri, novosti), obrazac za rezervaciju, potvrda s
// privatnom poveznicom i stranica Moja rezervacija za promjenu ili otkazivanje termina bez računa.
import { text } from './site-text.js'
import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { api, tokenFromLink, withQuery } from './api.js'
import { useAction, useQuery } from './hooks.js'
import { LatestNews } from './news.jsx'
import { formatDateTime, formatPrice, formatTime, nextDay, salonDate, today } from './time.js'
import { ConfirmButton, EmployeeSelect, ErrorMessage, Field, QueryFeedback, SlotPicker } from './ui.jsx'
import salon from './assets/salon.webp'

// Početna stranica. Odabrana usluga čuva se ovdje da poveznica na kartici usluge odmah popuni obrazac.
export function HomePage({ email }) {
  const services = useQuery('/services')
  const team = useQuery('/employees')
  const [serviceId, setServiceId] = useState('')

  return <>
    <section className="hero container">
      <div className="hero-copy">
        <h1>{text("booking.vrijeme_za")}<br /><em>{text("booking.dobru_frizuru")}</em></h1>
        <p>{text("booking.odaberite_uslugu_i_frizera_pa_rezervirajte_termin_koji")}</p>
        <Link className="button" to="/#rezervacija">{text("booking.rezerviraj_termin")}<span aria-hidden="true">↗</span></Link>
      </div>
      <img className="hero-image" src={salon} alt="" width="1280" height="1000" fetchPriority="high" />
    </section>
    <section id="rezervacija" className="container section">
      <div className="section-heading">
        <h2>{text("booking.rezervirajte_termin")}</h2>
        <Link to="/upravljanje">{text("booking.vec_imate_rezervaciju")}<span aria-hidden="true">↗</span></Link>
      </div>
      <BookingForm services={services} serviceId={serviceId} setServiceId={setServiceId} email={email} />
    </section>
    <LatestNews />
    <section id="usluge" className="container section">
      <h2>{text("admin.usluge")}</h2>
      <QueryFeedback query={services} empty={services.data?.length === 0} emptyMessage={text("booking.trenutacno_nema_usluga")} />
      <div className="cards">
        {services.data?.map((service) => <article key={service.id} className="panel service-card">
          <div className="split"><h3>{service.name}</h3><strong>{formatPrice(service.priceEur)}</strong></div>
          {service.description && <p>{service.description}</p>}
          <div className="split card-footer">
            <span className="muted">{service.durationMinutes}{text("booking.min")}</span>
            <Link to="/#rezervacija" onClick={() => setServiceId(String(service.id))}>{text("booking.odaberi_uslugu")}<span aria-hidden="true">↗</span>
            </Link>
          </div>
        </article>)}
      </div>
    </section>
    <section className="container section">
      <h2>{text("admin.frizeri")}</h2>
      <QueryFeedback query={team} empty={team.data?.length === 0} emptyMessage={text("booking.trenutacno_nema_aktivnih_frizera")} />
      <ul className="team-list">{team.data?.map((employee) => <li key={employee.id}>
        <span className="initial" aria-hidden="true">{employee.displayName.trim().charAt(0)}</span>
        <span>{employee.displayName}</span>
      </li>)}</ul>
    </section>
  </>
}

/**
 * Obrazac rezervacije: usluga, zatim frizer koji je radi, datum, slobodan termin i podaci klijenta.
 * Odabrani frizer i termin vrijede samo za uslugu i upit uz koje su odabrani, pa promjena usluge ili
 * datuma poništava stari odabir. Ako poslužitelj odbije rezervaciju (409 zauzet termin, 400 ili 404),
 * odabir se briše, a termini se dohvaćaju ponovno (revision + 1). E-mail prijavljenog korisnika je predložen.
 */
function BookingForm({ services, serviceId, setServiceId, email }) {
  const [employee, setEmployee] = useState({ id: '', service: '' })
  const [date, setDate] = useState(today)
  const [chosen, setChosen] = useState(null)
  const [revision, setRevision] = useState(0)
  const [booking, setBooking] = useState(null)
  const action = useAction()

  const employeeId = employee.service === serviceId ? employee.id : ''
  const employees = useQuery(serviceId ? withQuery('/employees', { serviceId }) : null)
  const slotsPath = serviceId && employeeId && date
    ? withQuery('/availability', { employeeId, serviceId, date }) : null
  const slots = useQuery(slotsPath, { revision })
  const start = chosen?.path === slotsPath && slots.data?.some((slot) => slot.startsAt === chosen.start)
    ? chosen.start : ''

  function submit(event) {
    event.preventDefault()
    if (!start) return
    const data = new FormData(event.currentTarget)
    action.run(async () => {
      try {
        const saved = await api('/bookings', { method: 'POST', body: {
          employeeId: Number(employeeId), serviceId: Number(serviceId), startsAt: start,
          customerName: data.get('customerName').trim(), customerEmail: data.get('customerEmail').trim(),
          customerPhone: data.get('customerPhone').trim() || null,
        } })
        setBooking(saved)
      } catch (error) {
        if (error.status === 409 || error.status === 400 || error.status === 404) {
          setChosen(null)
          setRevision((value) => value + 1)
        }
        throw error
      }
    })
  }

  if (booking) return <BookingConfirmation booking={booking} reset={() => {
    setBooking(null)
    setChosen(null)
    setRevision((value) => value + 1)
  }} />

  return <form className="panel stack booking-form" onSubmit={submit}>
    <fieldset className="form-grid columns-3" disabled={action.pending}>
      <Field label={text("admin.usluga")}><select value={serviceId} required onChange={(event) => {
        setServiceId(event.target.value); setChosen(null); setEmployee({ id: '', service: '' })
      }}>
        <option value="">{text("admin.odaberite_uslugu")}</option>
        {services.data?.map((service) => <option key={service.id} value={service.id}>
          {service.name} · {service.durationMinutes}{text("admin.min")}{formatPrice(service.priceEur)}
        </option>)}
      </select></Field>
      <EmployeeSelect employees={employees.data || []} value={employeeId}
        onChange={(id) => { setEmployee({ id, service: serviceId }); setChosen(null) }} />
      <Field label={text("booking.datum")}><input type="date" min={today()} value={date} required
        onChange={(event) => { setDate(event.target.value); setChosen(null) }} /></Field>
    </fieldset>
    <ErrorMessage error={services.error || employees.error} />
    {employees.data?.length === 0 && <p className="muted">{text("booking.za_tu_uslugu_trenutacno_nema_dostupnih_frizera")}</p>}
    {slotsPath && <fieldset disabled={action.pending}>
      <SlotPicker query={slots} selected={start} onSelect={(value) => setChosen({ path: slotsPath, start: value })}
        onNextDay={() => { setDate(nextDay(date)); setChosen(null) }} />
    </fieldset>}
    {slotsPath && <fieldset className="form-grid columns-3" disabled={action.pending}>
      <Field label={text("booking.ime_i_prezime")}><input name="customerName" autoComplete="name" maxLength={160} required /></Field>
      <Field label={text("auth.e_mail")}><input name="customerEmail" type="email" autoComplete="email" required maxLength={254}
        defaultValue={email} /></Field>
      <Field label={text("booking.telefon_opcionalno")}><input name="customerPhone" type="tel" autoComplete="tel" maxLength={40} /></Field>
    </fieldset>}
    <ErrorMessage error={action.error} />
    <div className="actions">
      <button className="button" disabled={!start || action.pending}>
        {action.pending ? text("booking.spremanje") : text("booking.potvrdi_rezervaciju")}
      </button>
    </div>
  </form>
}

// Potvrda s privatnom poveznicom. Token je u dijelu adrese iza znaka # (fragment), koji preglednik ne šalje
// poslužitelju. Kopiranje koristi međuspremnik, a ako on nije dostupan, označi tekst poveznice.
function BookingConfirmation({ booking, reset }) {
  const [copied, setCopied] = useState(false)
  const panel = useRef(null)
  const fragment = 'token=' + encodeURIComponent(booking.manageToken)
  const link = window.location.origin + '/upravljanje#' + fragment
  useEffect(() => { panel.current.scrollIntoView({ block: 'nearest' }) }, [])

  async function copy(event) {
    const input = event.currentTarget.previousElementSibling
    try {
      await navigator.clipboard.writeText(link)
      setCopied(true)
    } catch {
      input.focus()
      input.select()
    }
  }

  return <div className="panel stack" ref={panel}>
    <div role="status">
      <h3>{text("booking.rezervacija_je_potvrdena")}</h3>
      <p>{formatDateTime(booking.startsAt)} – {formatTime(booking.endsAt)}</p>
    </div>
    <p>{text("booking.spremite_privatnu_poveznicu_za_promjenu_ili_otkazivanje")}{formatDateTime(booking.manageTokenExpiresAt)}.</p>
    <div className="copy-row">
      <input aria-label={text("booking.privatna_poveznica")} value={link} readOnly onFocus={(event) => event.currentTarget.select()} />
      <button type="button" className="button secondary" onClick={copy}>{text("booking.kopiraj_poveznicu")}</button>
    </div>
    {copied && <p className="muted" role="status">{text("booking.poveznica_je_kopirana")}</p>}
    <div className="actions">
      <Link className="button secondary" to={'/upravljanje#' + fragment}>{text("booking.upravljaj_rezervacijom")}</Link>
      <button type="button" className="button secondary" onClick={reset}>{text("booking.nova_rezervacija")}</button>
    </div>
  </div>
}

// Stranica Moja rezervacija. Token čita iz fragmenta adrese (#token=…) ili iz zalijepljene poveznice, a
// fragment zatim uklanja iz adresne trake (navigate s replace: true), pa token ne ostaje vidljiv u adresi.
export function ManageBooking() {
  const location = useLocation()
  const navigate = useNavigate()
  const [entry, setEntry] = useState(null)
  const [entryError, setEntryError] = useState(null)
  useEffect(() => {
    if (!location.hash) return
    const provided = tokenFromLink(window.location.href)
    setEntry((previous) => provided ? { token: provided, key: (previous?.key || 0) + 1 } : null)
    setEntryError(provided ? null : new Error(text("booking.poveznica_za_rezervaciju_nije_valjana")))
    navigate('/upravljanje', { replace: true })
  }, [location.hash, location.key, navigate])

  function submit(event) {
    event.preventDefault()
    const provided = tokenFromLink(new FormData(event.currentTarget).get('link'))
    setEntryError(provided ? null : new Error(text("booking.unesite_valjanu_privatnu_poveznicu")))
    setEntry(provided ? { token: provided, key: 0 } : null)
  }

  return <div className="container page narrow">
    <h1>{text("booking.moja_rezervacija")}</h1>
    {entry ? <ManageDetails key={entry.key} token={entry.token} reset={() => setEntry(null)} /> :
      <form className="panel stack" onSubmit={submit}>
        <Field label={text("booking.privatna_poveznica")}><input name="link" required autoComplete="off" spellCheck={false}
          placeholder={text("booking.zalijepite_poveznicu_koju_ste_spremili")} /></Field>
        <ErrorMessage error={entryError} />
        <button className="button">{text("booking.otvori_rezervaciju")}</button>
      </form>}
  </div>
}

/**
 * Detalji rezervacije dohvaćeni tokenom (POST /bookings/manage, token u tijelu) te promjena termina i
 * otkazivanje. Novi termini nude se od datuma rezervacije, ili od danas ako je taj datum prošao. Nakon
 * pokušaja promjene termini se osvježavaju (revision), a otkazivanje traži potvrdu (ConfirmButton).
 */
function ManageDetails({ token, reset }) {
  const [chosenDate, setDate] = useState(null)
  const [start, setStart] = useState('')
  const [updated, setUpdated] = useState(null)
  const [cancelled, setCancelled] = useState(false)
  const [revision, setRevision] = useState(0)
  const [message, setMessage] = useState('')
  const action = useAction()
  const query = useQuery('/bookings/manage', { method: 'POST', body: { token } })
  const booking = updated || query.data
  const bookingDate = booking ? salonDate(booking.startsAt) : today()
  const date = chosenDate ?? (bookingDate > today() ? bookingDate : today())
  const slots = useQuery(booking && date && !cancelled ? '/bookings/manage/availability' : null,
    { method: 'POST', body: { token, date }, revision })

  function change(event) {
    event.preventDefault()
    action.run(async () => {
      setMessage('')
      try {
        setUpdated(await api('/bookings/manage/reschedule', { method: 'POST', body: { token, startsAt: start } }))
        setMessage(text("booking.termin_je_promijenjen"))
      } finally {
        setStart('')
        setRevision((value) => value + 1)
      }
    })
  }

  function cancel() {
    action.run(async () => {
      await api('/bookings/manage/cancel', { method: 'POST', body: { token } })
      setCancelled(true)
    })
  }

  return <div className="panel stack">
    <QueryFeedback query={query} />
    {cancelled ? <p className="notice" role="status">{text("admin.rezervacija_je_otkazana")}</p> :
      booking && <>
        <div>
          <h2>{booking.serviceName}</h2>
          <p>{booking.employeeName} · {formatDateTime(booking.startsAt)} – {formatTime(booking.endsAt)}</p>
        </div>
        <p className="muted">{text("booking.poveznica_vrijedi_do")}{formatDateTime(booking.expiresAt)}.</p>
        <form className="stack" onSubmit={change}>
          <fieldset disabled={action.pending}>
            <Field label={text("booking.novi_datum")}><input type="date" min={today()} value={date} required
              onChange={(event) => { setDate(event.target.value); setStart(''); setMessage('') }} /></Field>
            <SlotPicker query={slots} selected={start} onSelect={setStart}
              onNextDay={() => { setDate(nextDay(date)); setStart(''); setMessage('') }} />
          </fieldset>
          <div className="actions">
            <button className="button" disabled={action.pending || !start ||
              new Date(start).valueOf() === new Date(booking.startsAt).valueOf()}>{text("booking.promijeni_termin")}</button>
            <ConfirmButton className="button danger" disabled={action.pending} onConfirm={cancel}
              question={text("booking.zelite_li_otkazati_rezervaciju")}
              detail={booking.serviceName + ' · ' + formatDateTime(booking.startsAt)}>
              {text("booking.otkazi_rezervaciju")}</ConfirmButton>
          </div>
        </form>
        {message && <p className="notice" role="status">{message}</p>}
      </>}
    <ErrorMessage error={action.error} />
    <button type="button" className="text-button" onClick={reset}>{text("booking.unesi_drugu_poveznicu")}</button>
  </div>
}
