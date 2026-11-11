import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { api, tokenFromLink, withQuery } from './api.js'
import { useAction, useQuery } from './hooks.js'
import { formatDateTime, formatPrice, formatTime, today } from './time.js'
import { EmployeeSelect, ErrorMessage, Field, QueryFeedback, SlotPicker } from './ui.jsx'
import salon from './assets/salon.webp'

export function HomePage({ email }) {
  const services = useQuery('/services')
  const team = useQuery('/employees')
  const [serviceId, setServiceId] = useState('')

  return <>
    <section className="hero container">
      <div className="hero-copy">
        <h1>Vrijeme za<br /><em>dobru frizuru.</em></h1>
        <p>Odaberite uslugu i frizera pa rezervirajte termin koji vam odgovara.</p>
        <Link className="button" to="/#rezervacija">Rezerviraj termin <span aria-hidden="true">↗</span></Link>
      </div>
      <img className="hero-image" src={salon} alt="" width="1280" height="1000" fetchPriority="high" />
    </section>
    <section id="rezervacija" className="container section">
      <div className="section-heading">
        <h2>Rezervirajte termin</h2>
        <Link to="/upravljanje">Već imate rezervaciju? <span aria-hidden="true">↗</span></Link>
      </div>
      <BookingForm services={services} serviceId={serviceId} setServiceId={setServiceId} email={email} />
    </section>
    <section id="usluge" className="container section">
      <h2>Usluge</h2>
      <QueryFeedback query={services} empty={services.data?.length === 0} emptyMessage="Trenutačno nema usluga." />
      <div className="cards">
        {services.data?.map((service) => <article key={service.id} className="panel service-card">
          <div className="split"><h3>{service.name}</h3><strong>{formatPrice(service.priceEur)}</strong></div>
          {service.description && <p>{service.description}</p>}
          <div className="split card-footer">
            <span className="muted">{service.durationMinutes} min</span>
            <Link to="/#rezervacija" onClick={() => setServiceId(String(service.id))}>
              Odaberi uslugu <span aria-hidden="true">↗</span>
            </Link>
          </div>
        </article>)}
      </div>
    </section>
    <section className="container section">
      <h2>Frizeri</h2>
      <QueryFeedback query={team} empty={team.data?.length === 0} emptyMessage="Trenutačno nema aktivnih frizera." />
      <ul className="team-list">{team.data?.map((employee) => <li key={employee.id}>
        <span className="initial" aria-hidden="true">{employee.displayName.trim().charAt(0)}</span>
        <span>{employee.displayName}</span>
      </li>)}</ul>
    </section>
  </>
}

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
      <Field label="Usluga"><select value={serviceId} required onChange={(event) => {
        setServiceId(event.target.value); setChosen(null); setEmployee({ id: '', service: '' })
      }}>
        <option value="">Odaberite uslugu</option>
        {services.data?.map((service) => <option key={service.id} value={service.id}>
          {service.name} · {service.durationMinutes} min · {formatPrice(service.priceEur)}
        </option>)}
      </select></Field>
      <EmployeeSelect employees={employees.data || []} value={employeeId}
        onChange={(id) => { setEmployee({ id, service: serviceId }); setChosen(null) }} />
      <Field label="Datum"><input type="date" min={today()} value={date} required
        onChange={(event) => { setDate(event.target.value); setChosen(null) }} /></Field>
    </fieldset>
    <ErrorMessage error={services.error || employees.error} />
    {employees.data?.length === 0 && <p className="muted">Za tu uslugu trenutačno nema dostupnih frizera.</p>}
    {slotsPath && <fieldset disabled={action.pending}>
      <SlotPicker query={slots} selected={start} onSelect={(value) => setChosen({ path: slotsPath, start: value })} />
    </fieldset>}
    {slotsPath && <fieldset className="form-grid columns-3" disabled={action.pending}>
      <Field label="Ime i prezime"><input name="customerName" autoComplete="name" maxLength={160} required /></Field>
      <Field label="E-mail"><input name="customerEmail" type="email" autoComplete="email" required maxLength={254}
        defaultValue={email} /></Field>
      <Field label="Telefon (opcionalno)"><input name="customerPhone" type="tel" autoComplete="tel" maxLength={40} /></Field>
    </fieldset>}
    <ErrorMessage error={action.error} />
    <div className="actions">
      <button className="button" disabled={!start || action.pending}>
        {action.pending ? 'Spremanje…' : 'Potvrdi rezervaciju'}
      </button>
    </div>
  </form>
}

function BookingConfirmation({ booking, reset }) {
  const [copied, setCopied] = useState(false)
  const fragment = 'token=' + encodeURIComponent(booking.manageToken)
  const link = window.location.origin + '/upravljanje#' + fragment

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

  return <div className="panel stack">
    <div role="status">
      <h3>Rezervacija je potvrđena</h3>
      <p>{formatDateTime(booking.startsAt)} – {formatTime(booking.endsAt)}</p>
    </div>
    <p>Spremite privatnu poveznicu za promjenu ili otkazivanje. Vrijedi do {formatDateTime(booking.manageTokenExpiresAt)}.</p>
    <div className="copy-row">
      <input aria-label="Privatna poveznica" value={link} readOnly onFocus={(event) => event.currentTarget.select()} />
      <button type="button" className="button secondary" onClick={copy}>Kopiraj poveznicu</button>
    </div>
    {copied && <p className="muted" role="status">Poveznica je kopirana.</p>}
    <div className="actions">
      <Link className="button secondary" to={'/upravljanje#' + fragment}>Upravljaj rezervacijom</Link>
      <button type="button" className="button secondary" onClick={reset}>Nova rezervacija</button>
    </div>
  </div>
}

export function ManageBooking() {
  const location = useLocation()
  const navigate = useNavigate()
  const [entry, setEntry] = useState(null)
  const [entryError, setEntryError] = useState(null)
  useEffect(() => {
    if (!location.hash) return
    const provided = tokenFromLink(window.location.href)
    setEntry((previous) => provided ? { token: provided, key: (previous?.key || 0) + 1 } : null)
    setEntryError(provided ? null : new Error('Poveznica za rezervaciju nije valjana.'))
    navigate('/upravljanje', { replace: true })
  }, [location.hash, location.key, navigate])

  function submit(event) {
    event.preventDefault()
    const provided = tokenFromLink(new FormData(event.currentTarget).get('link'))
    setEntryError(provided ? null : new Error('Unesite valjanu privatnu poveznicu.'))
    setEntry(provided ? { token: provided, key: 0 } : null)
  }

  return <div className="container page narrow">
    <h1>Moja rezervacija</h1>
    {entry ? <ManageDetails key={entry.key} token={entry.token} reset={() => setEntry(null)} /> :
      <form className="panel stack" onSubmit={submit}>
        <Field label="Privatna poveznica"><input name="link" required autoComplete="off" spellCheck={false}
          placeholder="Zalijepite poveznicu koju ste spremili" /></Field>
        <ErrorMessage error={entryError} />
        <button className="button">Otvori rezervaciju</button>
      </form>}
  </div>
}

function ManageDetails({ token, reset }) {
  const [date, setDate] = useState(today)
  const [start, setStart] = useState('')
  const [updated, setUpdated] = useState(null)
  const [cancelled, setCancelled] = useState(false)
  const [revision, setRevision] = useState(0)
  const [message, setMessage] = useState('')
  const action = useAction()
  const query = useQuery('/bookings/manage', { method: 'POST', body: { token } })
  const booking = updated || query.data
  const slots = useQuery(booking && date && !cancelled ? '/bookings/manage/availability' : null,
    { method: 'POST', body: { token, date }, revision })

  function change(event) {
    event.preventDefault()
    action.run(async () => {
      setMessage('')
      try {
        setUpdated(await api('/bookings/manage/reschedule', { method: 'POST', body: { token, startsAt: start } }))
        setMessage('Termin je promijenjen.')
      } finally {
        setStart('')
        setRevision((value) => value + 1)
      }
    })
  }

  function cancel() {
    if (!window.confirm('Želite li otkazati rezervaciju?')) return
    action.run(async () => {
      await api('/bookings/manage/cancel', { method: 'POST', body: { token } })
      setCancelled(true)
    })
  }

  return <div className="panel stack">
    <QueryFeedback query={query} />
    {cancelled ? <p className="notice" role="status">Rezervacija je otkazana.</p> :
      booking && <>
        <div>
          <h2>{booking.serviceName}</h2>
          <p>{booking.employeeName} · {formatDateTime(booking.startsAt)} – {formatTime(booking.endsAt)}</p>
        </div>
        <p className="muted">Poveznica vrijedi do {formatDateTime(booking.expiresAt)}.</p>
        <form className="stack" onSubmit={change}>
          <fieldset disabled={action.pending}>
            <Field label="Novi datum"><input type="date" min={today()} value={date} required
              onChange={(event) => { setDate(event.target.value); setStart(''); setMessage('') }} /></Field>
            <SlotPicker query={slots} selected={start} onSelect={setStart} />
          </fieldset>
          <div className="actions">
            <button className="button" disabled={action.pending || !start ||
              new Date(start).valueOf() === new Date(booking.startsAt).valueOf()}>Promijeni termin</button>
            <button type="button" className="button danger" disabled={action.pending} onClick={cancel}>
              Otkaži rezervaciju
            </button>
          </div>
        </form>
        {message && <p className="notice" role="status">{message}</p>}
      </>}
    <ErrorMessage error={action.error} />
    <button type="button" className="text-button" onClick={reset}>Unesi drugu poveznicu</button>
  </div>
}
