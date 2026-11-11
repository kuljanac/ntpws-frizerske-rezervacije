import { useState } from 'react'
import { api } from './api.js'
import { useAction, useQuery } from './hooks.js'
import { formatDateTime, formatPrice, formatTime, salonDateTime } from './time.js'
import { EmployeeSelect, ErrorMessage, Field, QueryFeedback } from './ui.jsx'

const tabs = [
  ['services', 'Usluge'], ['employees', 'Frizeri'], ['schedule', 'Raspored i dodjele'],
  ['absences', 'Odsutnosti'], ['bookings', 'Rezervacije'], ['calendar', 'Google Calendar'],
]
const weekdays = ['Ponedjeljak', 'Utorak', 'Srijeda', 'Četvrtak', 'Petak', 'Subota', 'Nedjelja']
const statuses = { PENDING: 'Na čekanju', CONFIRMED: 'Potvrđena', CANCELLED: 'Otkazana', COMPLETED: 'Dovršena' }

export function AdminPage({ auth }) {
  const [tab, setTab] = useState('services')
  const shared = { auth }
  return <div className="container page">
    <h1>Administracija</h1>
    <nav className="tab-bar" aria-label="Administracija">
      {tabs.map(([id, label]) => <button key={id} type="button" aria-pressed={tab === id} onClick={() => setTab(id)}>
        {label}
      </button>)}
    </nav>
    {tab === 'services' && <CatalogPanel key="services" {...shared} services />}
    {tab === 'employees' && <CatalogPanel key="employees" {...shared} />}
    {tab === 'schedule' && <SchedulePanel {...shared} />}
    {tab === 'absences' && <AbsencePanel {...shared} />}
    {tab === 'bookings' && <BookingsPanel {...shared} />}
    {tab === 'calendar' && <CalendarPanel {...shared} />}
  </div>
}

function useAdmin(auth) {
  const [revision, setRevision] = useState(0)
  const [message, setMessage] = useState('')
  const action = useAction()
  function refresh() { setRevision((current) => current + 1) }
  function mutate(path, method, data, success, after) {
    action.run(async () => {
      setMessage('')
      const body = typeof data === 'function' ? data() : data
      await api('/admin' + path, { auth, method, body })
      after?.()
      setMessage(success)
      refresh()
    })
  }
  return { ...action, message, revision, refresh, mutate }
}

function MutationFeedback({ state }) {
  return <>
    <ErrorMessage error={state.error} />
    {state.message && <p className="notice" role="status">{state.message}</p>}
  </>
}

function CatalogPanel({ auth, services = false }) {
  const [editing, setEditing] = useState(null)
  const [formVersion, setFormVersion] = useState(0)
  const state = useAdmin(auth)
  const path = services ? '/services' : '/employees'
  const list = useQuery('/admin' + path, { auth, revision: state.revision })

  function submit(event) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const body = services ? {
      name: form.get('name').trim(), description: form.get('description').trim() || null,
      durationMinutes: Number(form.get('durationMinutes')), priceEur: Number(form.get('priceEur')),
    } : { displayName: form.get('displayName').trim() }
    state.mutate(editing ? path + '/' + editing.id : path, editing ? 'PUT' : 'POST',
      body, editing ? 'Promjene su spremljene.' : 'Zapis je dodan.', () => {
        setEditing(null)
        setFormVersion((current) => current + 1)
      })
  }

  return <section className="stack">
    <h2>{services ? 'Usluge' : 'Frizeri'}</h2>
    <form className="panel stack" key={editing?.id || 'new-' + formVersion} onSubmit={submit}>
      <h3>{editing ? 'Uredi zapis' : services ? 'Dodaj uslugu' : 'Dodaj frizera'}</h3>
      <fieldset disabled={state.pending} className="form-grid columns-3">
        {services ? <>
          <Field label="Naziv usluge"><input name="name" maxLength={160} defaultValue={editing?.name} required /></Field>
          <Field label="Trajanje (minute)"><input name="durationMinutes" type="number" min="5" max="720"
            defaultValue={editing?.durationMinutes ?? 30} required /></Field>
          <Field label="Cijena (€)"><input name="priceEur" type="number" min="0" max="99999999.99" step="0.01"
            defaultValue={editing?.priceEur} required /></Field>
          <Field label="Opis"><textarea name="description" maxLength={500} defaultValue={editing?.description ?? ''} /></Field>
        </> : <Field label="Ime frizera"><input name="displayName" defaultValue={editing?.displayName}
          maxLength={160} required /></Field>}
      </fieldset>
      <div className="actions">
        <button className="button" disabled={state.pending}>{editing ? 'Spremi promjene' : 'Dodaj'}</button>
        {editing && <button type="button" className="button secondary" disabled={state.pending}
          onClick={() => setEditing(null)}>Odustani</button>}
      </div>
    </form>
    <MutationFeedback state={state} />
    <QueryFeedback query={list} empty={list.data?.length === 0} />
    {list.data?.length > 0 && <div className="record-list">
      {list.data.map((item) => <div className="record" key={item.id}>
        <div><strong>{item.name || item.displayName}</strong>
          <p className="muted">{services && formatPrice(item.priceEur) + ' · ' + item.durationMinutes + ' min · '}
            {item.active ? 'Aktivno' : 'Deaktivirano'}</p></div>
        <div className="actions">
          <button type="button" className="button secondary small" disabled={state.pending}
            onClick={() => setEditing(item)}>Uredi</button>
          {item.active && <button type="button" className="button danger small" disabled={state.pending}
            onClick={() => {
              if (window.confirm('Deaktivirati ovaj zapis?')) {
                state.mutate(path + '/' + item.id, 'DELETE', undefined, 'Zapis je deaktiviran.', () => {
                  if (editing?.id === item.id) setEditing(null)
                })
              }
            }}>Deaktiviraj</button>}
        </div>
      </div>)}
    </div>}
  </section>
}

function SchedulePanel({ auth }) {
  const [employeeId, setEmployeeId] = useState('')
  const [serviceId, setServiceId] = useState('')
  const [day, setDay] = useState('1')
  const state = useAdmin(auth)
  const employees = useQuery('/admin/employees', { auth })
  const services = useQuery('/admin/services', { auth })
  const assignments = useQuery(employeeId ? '/admin/employee-services' : null, { auth, revision: state.revision })
  const hours = useQuery(employeeId ? '/admin/working-hours' : null, { auth, revision: state.revision })
  const current = hours.data?.find((item) => item.employeeId === Number(employeeId) && item.isoDay === Number(day))
  const links = assignments.data?.filter((item) => item.employeeId === Number(employeeId)) || []
  const available = services.data?.filter((service) => service.active && !links.some((item) => item.serviceId === service.id))
  const employeePath = '/employees/' + employeeId
  const hoursPath = employeePath + '/hours/' + day

  function saveHours(event) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    state.mutate(hoursPath, 'PUT', { startTime: form.get('start'), endTime: form.get('end') }, 'Radno vrijeme je spremljeno.')
  }

  return <section className="stack">
    <h2>Raspored i dodjele</h2>
    <div className="panel stack">
      <EmployeeSelect employees={employees.data || []} value={employeeId}
        onChange={(id) => { setEmployeeId(id); setServiceId('') }} />
      <QueryFeedback query={employees} />
    </div>
    <MutationFeedback state={state} />
    {employeeId && <div className="form-grid columns-2">
      <section className="panel stack">
        <h3>Dodijeljene usluge</h3>
        <ErrorMessage error={assignments.error || services.error} />
        <form className="stack" onSubmit={(event) => {
          event.preventDefault()
          state.mutate(employeePath + '/services/' + serviceId, 'POST', undefined, 'Usluga je dodijeljena.',
            () => setServiceId(''))
        }}>
          <Field label="Usluga"><select required value={serviceId} onChange={(event) => setServiceId(event.target.value)}>
            <option value="">Odaberite uslugu</option>
            {available?.map((service) => <option key={service.id} value={service.id}>{service.name}</option>)}
          </select></Field>
          <button className="button" disabled={!serviceId || state.pending || assignments.loading}>Dodijeli</button>
        </form>
        <QueryFeedback query={assignments} empty={Boolean(assignments.data && !links.length)}
          emptyMessage="Nema dodijeljenih usluga." />
        {links.map(({ serviceId: id }) => <div key={id} className="split row-line">
          <span>{services.data?.find((service) => service.id === id)?.name || '#' + id}</span>
          <button type="button" className="button danger small" disabled={state.pending}
            onClick={() => state.mutate(employeePath + '/services/' + id, 'DELETE', undefined, 'Dodjela je uklonjena.')}>
            Ukloni
          </button>
        </div>)}
      </section>
      <section className="panel stack">
        <h3>Tjedno radno vrijeme</h3>
        <Field label="Dan"><select value={day} onChange={(event) => setDay(event.target.value)}>
          {weekdays.map((name, index) => <option key={name} value={index + 1}>{name}</option>)}
        </select></Field>
        <QueryFeedback query={hours} />
        {hours.data && <form className="stack" onSubmit={saveHours} key={hoursPath + '-' + state.revision}>
          <div className="form-grid columns-2">
            <Field label="Početak rada"><input name="start" type="time" defaultValue={current?.startTime?.slice(0, 5)} required /></Field>
            <Field label="Kraj rada"><input name="end" type="time" defaultValue={current?.endTime?.slice(0, 5)} required /></Field>
          </div>
          <div className="actions">
            <button className="button" disabled={state.pending}>Spremi raspored</button>
            {current && <button type="button" className="button danger" disabled={state.pending}
              onClick={() => state.mutate(hoursPath, 'DELETE', undefined, 'Radno vrijeme je uklonjeno.')}>
              Ukloni raspored
            </button>}
          </div>
        </form>}
      </section>
    </div>}
  </section>
}

function AbsencePanel({ auth }) {
  const [employeeId, setEmployeeId] = useState('')
  const state = useAdmin(auth)
  const employees = useQuery('/admin/employees', { auth })
  const absences = useQuery('/admin/absences', { auth, revision: state.revision })

  function submit(event) {
    event.preventDefault()
    const element = event.currentTarget
    const form = new FormData(element)
    state.mutate('/absences', 'POST', () => ({
      employeeId: Number(employeeId),
      startsAt: salonDateTime(form.get('start')), endsAt: salonDateTime(form.get('end')),
      reason: form.get('reason').trim() || null,
    }), 'Odsutnost je dodana.', () => element.reset())
  }

  return <section className="stack">
    <h2>Odsutnosti</h2>
    <form className="panel stack" onSubmit={submit}>
      <fieldset className="form-grid columns-3" disabled={state.pending}>
        <EmployeeSelect employees={employees.data || []} value={employeeId} onChange={setEmployeeId} activeOnly />
        <Field label="Početak odsutnosti"><input name="start" type="datetime-local" required /></Field>
        <Field label="Kraj odsutnosti"><input name="end" type="datetime-local" required /></Field>
        <Field label="Razlog (opcionalno)"><input name="reason" maxLength={250} /></Field>
      </fieldset>
      <p className="muted">Vremenska zona: Europe/Zagreb.</p>
      <ErrorMessage error={employees.error} />
      <button className="button" disabled={state.pending}>Dodaj odsutnost</button>
    </form>
    <MutationFeedback state={state} />
    <QueryFeedback query={absences} empty={absences.data?.length === 0} emptyMessage="Nema zabilježenih odsutnosti." />
    {absences.data?.length > 0 && <div className="record-list">
      {absences.data.map((item) => <div className="record" key={item.id}>
        <div><strong>{employees.data?.find((employee) => employee.id === item.employeeId)?.displayName || '#' + item.employeeId}</strong>
          <p>{formatDateTime(item.startsAt)} – {formatDateTime(item.endsAt)}</p>
          {item.reason && <p className="muted">{item.reason}</p>}
        </div>
        <button type="button" className="button danger small" disabled={state.pending}
          onClick={() => {
            if (window.confirm('Ukloniti ovu odsutnost?')) {
              state.mutate('/absences/' + item.id, 'DELETE', undefined, 'Odsutnost je uklonjena.')
            }
          }}>Ukloni</button>
      </div>)}
    </div>}
  </section>
}

function BookingsPanel({ auth }) {
  const state = useAdmin(auth)
  const bookings = useQuery('/admin/bookings', { auth, revision: state.revision })
  const employees = useQuery('/admin/employees', { auth })
  const services = useQuery('/admin/services', { auth })

  return <section className="stack">
    <div className="section-heading"><div><h2>Rezervacije</h2><p className="muted">Zadnjih 100 termina po datumu.</p></div>
      <button type="button" className="button secondary" onClick={state.refresh}>Osvježi</button></div>
    <MutationFeedback state={state} />
    <ErrorMessage error={employees.error || services.error} />
    <QueryFeedback query={bookings} empty={bookings.data?.length === 0} emptyMessage="Nema rezervacija." />
    {bookings.data?.length > 0 && <div className="record-list">
      {bookings.data.map((booking) => <div className="record" key={booking.id}>
        <div>
          <strong>{booking.customerName} · {formatDateTime(booking.startsAt)} – {formatTime(booking.endsAt)}</strong>
          <p>{booking.customerEmail}</p>
          <p className="muted">{services.data?.find((service) => service.id === booking.serviceId)?.name || '#' + booking.serviceId}
            {' · '}{employees.data?.find((employee) => employee.id === booking.employeeId)?.displayName || '#' + booking.employeeId}
            {' · '}{statuses[booking.status] || booking.status}</p>
        </div>
        {['PENDING', 'CONFIRMED'].includes(booking.status) && <button type="button" className="button danger small"
          disabled={state.pending} onClick={() => {
            if (window.confirm('Otkazati rezervaciju?')) {
              state.mutate('/bookings/' + booking.id + '/cancel', 'PUT', undefined, 'Rezervacija je otkazana.')
            }
          }}>Otkaži</button>}
      </div>)}
    </div>}
  </section>
}

function CalendarPanel({ auth }) {
  const [revision, setRevision] = useState(0)
  const status = useQuery('/admin/calendar/status', { auth, revision })
  return <section className="panel stack">
    <h2>Google Calendar</h2>
    <QueryFeedback query={status} />
    {status.data && <>
      <p>{status.data.enabled ? 'Sinkronizacija je uključena.' : 'Sinkronizacija je isključena.'}</p>
      <dl className="calendar-stats">
        <div><dt>Na čekanju</dt><dd>{status.data.pending}</dd></div>
        <div><dt>Ponovni pokušaji</dt><dd>{status.data.retrying}</dd></div>
      </dl>
    </>}
    <button type="button" className="button secondary" onClick={() => setRevision((value) => value + 1)}>Osvježi stanje</button>
  </section>
}
