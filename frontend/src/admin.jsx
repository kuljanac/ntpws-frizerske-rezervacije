// Administracija (samo ADMIN): kartice za usluge, frizere, raspored i dodjele, odsutnosti, rezervacije,
// korisnike i stanje Google Calendara. Svi pozivi idu na /api/admin, gdje poslužitelj provjerava ulogu.
import { text } from './site-text.js'
import { useState } from 'react'
import { api, withQuery } from './api.js'
import { useAction, useQuery } from './hooks.js'
import { roles } from './project.jsx'
import { formatDateTime, formatPrice, formatTime, salonDateTime } from './time.js'
import { ConfirmButton, EmployeeSelect, ErrorMessage, Field, Pagination, QueryFeedback } from './ui.jsx'

const tabs = () => [
  ['services', text("admin.usluge")], ['employees', text("admin.frizeri")], ['schedule', text("admin.raspored_i_dodjele")],
  ['absences', text("admin.odsutnosti")], ['bookings', text("admin.rezervacije")], ['users', text("admin.korisnici")],
  ['calendar', text("admin.google_calendar")],
]
const weekdays = () => [text("admin.ponedjeljak"), text("admin.utorak"), text("admin.srijeda"), text("admin.cetvrtak"), text("admin.petak"), text("admin.subota"), text("admin.nedjelja")]
const statuses = () => ({ PENDING: text("admin.na_cekanju"), CONFIRMED: text("admin.potvrdena"), CANCELLED: text("admin.otkazana"), COMPLETED: text("admin.dovrsena") })

// Odabrana kartica prikazuje jedan panel; svaki panel sam dohvaća svoje podatke.
export function AdminPage({ account }) {
  const [tab, setTab] = useState('services')
  return <div className="container page">
    <h1>{text("admin.administracija")}</h1>
    <nav className="tab-bar" aria-label={text("admin.administracija")}>
      {tabs().map(([id, label]) => <button key={id} type="button" aria-pressed={tab === id} onClick={() => setTab(id)}>
        {label}
      </button>)}
    </nav>
    {tab === 'services' && <CatalogPanel key="services" services />}
    {tab === 'employees' && <CatalogPanel key="employees" />}
    {tab === 'schedule' && <SchedulePanel />}
    {tab === 'absences' && <AbsencePanel />}
    {tab === 'bookings' && <BookingsPanel />}
    {tab === 'users' && <UsersPanel ownId={account.id} />}
    {tab === 'calendar' && <CalendarPanel />}
  </div>
}

// Zajednička kuka panela: mutate() šalje izmjenu na /api/admin, a povećanje revision osvježava popise.
// data može biti funkcija, pa se pogreška pri pripremi tijela (npr. neispravno vrijeme) prikaže kao pogreška akcije.
function useAdmin() {
  const [revision, setRevision] = useState(0)
  const [message, setMessage] = useState('')
  const action = useAction()
  function refresh() { setRevision((current) => current + 1) }
  function mutate(path, method, data, success, after) {
    action.run(async () => {
      setMessage('')
      const body = typeof data === 'function' ? data() : data
      await api('/admin' + path, { method, body })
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

// Usluge (services) ili frizeri: dodavanje, uređivanje i deaktivacija. Isti obrazac služi za novi i postojeći
// zapis; promjena key-a obrasca vraća ga u početno stanje nakon spremanja.
function CatalogPanel({ services = false }) {
  const [editing, setEditing] = useState(null)
  const [formVersion, setFormVersion] = useState(0)
  const state = useAdmin()
  const path = services ? '/services' : '/employees'
  const list = useQuery('/admin' + path, { revision: state.revision })

  function submit(event) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const body = services ? {
      name: form.get('name').trim(), description: form.get('description').trim() || null,
      durationMinutes: Number(form.get('durationMinutes')), priceEur: Number(form.get('priceEur')),
    } : { displayName: form.get('displayName').trim() }
    state.mutate(editing ? path + '/' + editing.id : path, editing ? 'PUT' : 'POST',
      body, editing ? text("admin.promjene_su_spremljene") : text("admin.zapis_je_dodan"), () => {
        setEditing(null)
        setFormVersion((current) => current + 1)
      })
  }

  return <section className="stack">
    <h2>{services ? text("admin.usluge") : text("admin.frizeri")}</h2>
    <form className="panel stack" key={editing?.id || 'new-' + formVersion} onSubmit={submit}>
      <h3>{editing ? text("admin.uredi_zapis") : services ? text("admin.dodaj_uslugu") : text("admin.dodaj_frizera")}</h3>
      <fieldset disabled={state.pending} className="form-grid columns-3">
        {services ? <>
          <Field label={text("admin.naziv_usluge")}><input name="name" maxLength={160} defaultValue={editing?.name} required /></Field>
          <Field label={text("admin.trajanje_minute")}><input name="durationMinutes" type="number" min="5" max="720"
            defaultValue={editing?.durationMinutes ?? 30} required /></Field>
          <Field label={text("admin.cijena")}><input name="priceEur" type="number" min="0" max="99999999.99" step="0.01"
            defaultValue={editing?.priceEur} required /></Field>
          <Field label={text("admin.opis")}><textarea name="description" maxLength={500} defaultValue={editing?.description ?? ''} /></Field>
        </> : <Field label={text("admin.ime_frizera")}><input name="displayName" defaultValue={editing?.displayName}
          maxLength={160} required /></Field>}
      </fieldset>
      <div className="actions">
        <button className="button" disabled={state.pending}>{editing ? text("admin.spremi_promjene") : text("admin.dodaj")}</button>
        {editing && <button type="button" className="button secondary" disabled={state.pending}
          onClick={() => setEditing(null)}>{text("admin.odustani")}</button>}
      </div>
    </form>
    <MutationFeedback state={state} />
    <QueryFeedback query={list} empty={list.data?.length === 0} />
    {list.data?.length > 0 && <div className="record-list">
      {list.data.map((item) => <div className="record" key={item.id}>
        <div><strong>{item.name || item.displayName}</strong>
          <p className="muted">{services && formatPrice(item.priceEur) + ' · ' + item.durationMinutes + text("admin.min")}
            {item.active ? text("admin.aktivno") : text("admin.deaktivirano")}</p></div>
        <div className="actions">
          <button type="button" className="button secondary small" disabled={state.pending}
            onClick={() => setEditing(item)}>{text("admin.uredi")}</button>
          {item.active && <ConfirmButton className="button danger small" disabled={state.pending}
            question={text("admin.deaktivirati_ovaj_zapis")} detail={item.name || item.displayName}
            onConfirm={() => state.mutate(path + '/' + item.id, 'DELETE', undefined, text("admin.zapis_je_deaktiviran"), () => {
              if (editing?.id === item.id) setEditing(null)
            })}>{text("admin.deaktiviraj")}</ConfirmButton>}
        </div>
      </div>)}
    </div>}
  </section>
}

// Za odabranog frizera: dodjela usluga koje radi i radno vrijeme za svaki dan u tjednu.
function SchedulePanel() {
  const [employeeId, setEmployeeId] = useState('')
  const [serviceId, setServiceId] = useState('')
  const [day, setDay] = useState('1')
  const state = useAdmin()
  const employees = useQuery('/admin/employees')
  const services = useQuery('/admin/services')
  const assignments = useQuery(employeeId ? '/admin/employee-services' : null, { revision: state.revision })
  const hours = useQuery(employeeId ? '/admin/working-hours' : null, { revision: state.revision })
  const current = hours.data?.find((item) => item.employeeId === Number(employeeId) && item.isoDay === Number(day))
  const links = assignments.data?.filter((item) => item.employeeId === Number(employeeId)) || []
  const available = services.data?.filter((service) => service.active && !links.some((item) => item.serviceId === service.id))
  const employeePath = '/employees/' + employeeId
  const hoursPath = employeePath + '/hours/' + day

  function saveHours(event) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    state.mutate(hoursPath, 'PUT', { startTime: form.get('start'), endTime: form.get('end') }, text("admin.radno_vrijeme_je_spremljeno"))
  }

  return <section className="stack">
    <h2>{text("admin.raspored_i_dodjele")}</h2>
    <div className="panel stack">
      <EmployeeSelect employees={employees.data || []} value={employeeId}
        onChange={(id) => { setEmployeeId(id); setServiceId('') }} />
      <QueryFeedback query={employees} />
    </div>
    <MutationFeedback state={state} />
    {employeeId && <div className="form-grid columns-2">
      <section className="panel stack">
        <h3>{text("admin.dodijeljene_usluge")}</h3>
        <ErrorMessage error={assignments.error || services.error} />
        <form className="stack" onSubmit={(event) => {
          event.preventDefault()
          state.mutate(employeePath + '/services/' + serviceId, 'POST', undefined, text("admin.usluga_je_dodijeljena"),
            () => setServiceId(''))
        }}>
          <Field label={text("admin.usluga")}><select required value={serviceId} onChange={(event) => setServiceId(event.target.value)}>
            <option value="">{text("admin.odaberite_uslugu")}</option>
            {available?.map((service) => <option key={service.id} value={service.id}>{service.name}</option>)}
          </select></Field>
          <button className="button" disabled={!serviceId || state.pending || assignments.loading}>{text("admin.dodijeli")}</button>
        </form>
        <QueryFeedback query={assignments} empty={Boolean(assignments.data && !links.length)}
          emptyMessage={text("admin.nema_dodijeljenih_usluga")} />
        {links.map(({ serviceId: id }) => <div key={id} className="split row-line">
          <span>{services.data?.find((service) => service.id === id)?.name || '#' + id}</span>
          <button type="button" className="button danger small" disabled={state.pending}
            onClick={() => state.mutate(employeePath + '/services/' + id, 'DELETE', undefined, text("admin.dodjela_je_uklonjena"))}>{text("admin.ukloni")}</button>
        </div>)}
      </section>
      <section className="panel stack">
        <h3>{text("admin.tjedno_radno_vrijeme")}</h3>
        <Field label={text("admin.dan")}><select value={day} onChange={(event) => setDay(event.target.value)}>
          {weekdays().map((name, index) => <option key={name} value={index + 1}>{name}</option>)}
        </select></Field>
        <QueryFeedback query={hours} />
        {hours.data && <form className="stack" onSubmit={saveHours} key={hoursPath + '-' + state.revision}>
          <div className="form-grid columns-2">
            <Field label={text("admin.pocetak_rada")}><input name="start" type="time" defaultValue={current?.startTime?.slice(0, 5)} required /></Field>
            <Field label={text("admin.kraj_rada")}><input name="end" type="time" defaultValue={current?.endTime?.slice(0, 5)} required /></Field>
          </div>
          <div className="actions">
            <button className="button" disabled={state.pending}>{text("admin.spremi_raspored")}</button>
            {current && <button type="button" className="button danger" disabled={state.pending}
              onClick={() => state.mutate(hoursPath, 'DELETE', undefined, text("admin.radno_vrijeme_je_uklonjeno"))}>{text("admin.ukloni_raspored")}</button>}
          </div>
        </form>}
      </section>
    </div>}
  </section>
}

// Odsutnosti frizera. Vrijeme iz polja datetime-local tumači se u zoni salona (salonDateTime u time.js).
function AbsencePanel() {
  const [employeeId, setEmployeeId] = useState('')
  const state = useAdmin()
  const employees = useQuery('/admin/employees')
  const absences = useQuery('/admin/absences', { revision: state.revision })

  function submit(event) {
    event.preventDefault()
    const element = event.currentTarget
    const form = new FormData(element)
    state.mutate('/absences', 'POST', () => ({
      employeeId: Number(employeeId),
      startsAt: salonDateTime(form.get('start')), endsAt: salonDateTime(form.get('end')),
      reason: form.get('reason').trim() || null,
    }), text("admin.odsutnost_je_dodana"), () => element.reset())
  }

  return <section className="stack">
    <h2>{text("admin.odsutnosti")}</h2>
    <form className="panel stack" onSubmit={submit}>
      <fieldset className="form-grid columns-3" disabled={state.pending}>
        <EmployeeSelect employees={employees.data || []} value={employeeId} onChange={setEmployeeId} activeOnly />
        <Field label={text("admin.pocetak_odsutnosti")}><input name="start" type="datetime-local" required /></Field>
        <Field label={text("admin.kraj_odsutnosti")}><input name="end" type="datetime-local" required /></Field>
        <Field label={text("admin.razlog_opcionalno")}><input name="reason" maxLength={250} /></Field>
      </fieldset>
      <p className="muted">{text("admin.vremenska_zona_europe_zagreb")}</p>
      <ErrorMessage error={employees.error} />
      <button className="button" disabled={state.pending}>{text("admin.dodaj_odsutnost")}</button>
    </form>
    <MutationFeedback state={state} />
    <QueryFeedback query={absences} empty={absences.data?.length === 0} emptyMessage={text("admin.nema_zabiljezenih_odsutnosti")} />
    {absences.data?.length > 0 && <div className="record-list">
      {absences.data.map((item) => <div className="record" key={item.id}>
        <div><strong>{employees.data?.find((employee) => employee.id === item.employeeId)?.displayName || '#' + item.employeeId}</strong>
          <p>{formatDateTime(item.startsAt)} – {formatDateTime(item.endsAt)}</p>
          {item.reason && <p className="muted">{item.reason}</p>}
        </div>
        <ConfirmButton className="button danger small" disabled={state.pending}
          question={text("admin.ukloniti_ovu_odsutnost")}
          detail={formatDateTime(item.startsAt) + ' – ' + formatDateTime(item.endsAt)}
          onConfirm={() => state.mutate('/absences/' + item.id, 'DELETE', undefined, text("admin.odsutnost_je_uklonjena"))}>
          {text("admin.ukloni")}</ConfirmButton>
      </div>)}
    </div>}
  </section>
}

// Zadnjih 100 rezervacija s podacima klijenta, stanjem Google Calendara i otkazivanjem aktivnih.
function BookingsPanel() {
  const state = useAdmin()
  const bookings = useQuery('/admin/bookings', { revision: state.revision })
  const employees = useQuery('/admin/employees')
  const services = useQuery('/admin/services')

  return <section className="stack">
    <div className="section-heading"><div><h2>{text("admin.rezervacije")}</h2><p className="muted">{text("admin.zadnjih_100_termina_po_datumu")}</p></div>
      <button type="button" className="button secondary" onClick={state.refresh}>{text("admin.osvjezi")}</button></div>
    <MutationFeedback state={state} />
    <ErrorMessage error={employees.error || services.error} />
    <QueryFeedback query={bookings} empty={bookings.data?.length === 0} emptyMessage={text("admin.nema_rezervacija")} />
    {bookings.data?.length > 0 && <div className="record-list">
      {bookings.data.map((booking) => <div className="record" key={booking.id}>
        <div>
          <strong>{booking.customerName} · {formatDateTime(booking.startsAt)} – {formatTime(booking.endsAt)}</strong>
          <p>{booking.customerEmail}</p>
          <p className="muted">{services.data?.find((service) => service.id === booking.serviceId)?.name || '#' + booking.serviceId}
            {' · '}{employees.data?.find((employee) => employee.id === booking.employeeId)?.displayName || '#' + booking.employeeId}
            {' · '}{statuses()[booking.status] || booking.status}</p>
          <CalendarState booking={booking} />
        </div>
        {['PENDING', 'CONFIRMED'].includes(booking.status) && <ConfirmButton className="button danger small"
          disabled={state.pending} question={text("admin.otkazati_rezervaciju")}
          detail={booking.customerName + ' · ' + formatDateTime(booking.startsAt)}
          onConfirm={() => state.mutate('/bookings/' + booking.id + '/cancel', 'PUT', undefined, text("admin.rezervacija_je_otkazana"))}>
          {text("admin.otkazi")}</ConfirmButton>}
      </div>)}
    </div>}
  </section>
}

// Stanje sinkronizacije jedne rezervacije: čeka u redu ili vrijeme sinkronizacije i poveznica na događaj.
function CalendarState({ booking }) {
  if (booking.calendarPending) return <p className="muted">{text("admin.google_calendar_ceka_sinkronizaciju")}</p>
  if (!booking.calendarSyncedAt) return null
  return <p className="muted">{text("admin.google_calendar_sinkronizirano")}{formatDateTime(booking.calendarSyncedAt)}
    {booking.calendarEventLink && <>{' · '}<a href={booking.calendarEventLink} target="_blank" rel="noreferrer">
      {text("admin.otvori_dogadaj")}</a></>}</p>
}

// Korisnici: pretraga, filtri i straničenje, promjena uloge te aktivacija i deaktivacija. Vlastiti račun
// nema kontrole, a poslužitelj bi takvu izmjenu ionako odbio (403).
function UsersPanel({ ownId }) {
  const state = useAdmin()
  const [filters, setFilters] = useState({ q: '', role: '', active: '' })
  const [page, setPage] = useState(0)
  const users = useQuery(withQuery('/admin/users', { ...filters, page }), { revision: state.revision })

  function search(event) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setFilters({ q: form.get('q').trim(), role: form.get('role'), active: form.get('active') })
    setPage(0)
  }

  function setActive(user, active) {
    state.mutate('/users/' + user.id + '/active', 'PUT', { active },
      active ? text("admin.racun_je_aktiviran") : text("admin.racun_je_deaktiviran"))
  }

  return <section className="stack">
    <h2>{text("admin.korisnici")}</h2>
    <form className="panel form-grid filters" onSubmit={search}>
      <Field label={text("admin.pretrazi_korisnike")}><input type="search" name="q" maxLength={120} /></Field>
      <Field label={text("project.uloga")}><select name="role">
        <option value="">{text("admin.sve_uloge")}</option>
        {Object.entries(roles()).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
      </select></Field>
      <Field label={text("news.status")}><select name="active">
        <option value="">{text("news.svi_statusi")}</option>
        <option value="true">{text("admin.aktivan")}</option><option value="false">{text("admin.deaktiviran")}</option>
      </select></Field>
      <button className="button secondary">{text("news.primijeni_filtre")}</button>
    </form>
    <MutationFeedback state={state} />
    <QueryFeedback query={users} empty={users.data?.items.length === 0} emptyMessage={text("admin.nema_korisnika_za_odabrane_filtre")} />
    {users.data?.items.length > 0 && <div className="record-list">
      {users.data.items.map((user) => <div className="record" key={user.id}>
        <div>
          <strong>{user.displayName || user.email}</strong>{' '}
          <span className={user.active ? 'badge' : 'badge off'}>{user.active ? text("admin.aktivan") : text("admin.deaktiviran")}</span>
          <p>{user.email}</p>
          <p className="muted">{text("admin.registriran")}{formatDateTime(user.createdAt)}</p>
        </div>
        {user.id === ownId ? <p className="muted">{roles()[user.role]} · {text("admin.vas_racun")}</p>
          : <div className="user-controls">
            <Field label={text("project.uloga")}><select value={user.role} disabled={state.pending}
              onChange={(event) => state.mutate('/users/' + user.id + '/role', 'PUT', { role: event.target.value },
                text("admin.uloga_je_promijenjena"))}>
              {Object.entries(roles()).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select></Field>
            <ConfirmButton className={user.active ? 'button danger small' : 'button secondary small'}
              disabled={state.pending} onConfirm={() => setActive(user, !user.active)} detail={user.email}
              question={user.active ? text("admin.deaktivirati_racun_korisnik_ce_odmah_biti_odjavljen") : text("admin.aktivirati_racun")}>
              {user.active ? text("admin.deaktiviraj") : text("admin.aktiviraj")}</ConfirmButton>
          </div>}
      </div>)}
    </div>}
    <Pagination page={page} setPage={setPage} hasMore={users.data?.hasMore} />
  </section>
}

// Stanje reda za Google Calendar: zapisi na čekanju, ponovni pokušaji, zadnja uspješna sinkronizacija i zadnja pogreška.
function CalendarPanel() {
  const [revision, setRevision] = useState(0)
  const status = useQuery('/admin/calendar/status', { revision })
  return <section className="panel stack">
    <h2>{text("admin.google_calendar")}</h2>
    <QueryFeedback query={status} />
    {status.data && <>
      <p>{status.data.enabled ? text("admin.sinkronizacija_je_ukljucena") : text("admin.sinkronizacija_je_iskljucena")}</p>
      <dl className="calendar-stats">
        <div><dt>{text("admin.na_cekanju")}</dt><dd>{status.data.pending}</dd></div>
        <div><dt>{text("admin.ponovni_pokusaji")}</dt><dd>{status.data.retrying}</dd></div>
      </dl>
      <p>{text("admin.zadnja_uspjesna_sinkronizacija")}<strong>{status.data.lastSuccessAt
        ? formatDateTime(status.data.lastSuccessAt) : text("admin.jos_nije_bilo")}</strong></p>
      {status.data.lastError && <p className="notice error" role="status">{text("admin.zadnja_pogreska_servisa")}
        {status.data.lastError} · {formatDateTime(status.data.lastErrorAt)}. {text("admin.zapis_ostaje_u_redu_za_ponovni_pokusaj")}</p>}
    </>}
    <button type="button" className="button secondary" onClick={() => setRevision((value) => value + 1)}>{text("admin.osvjezi_stanje")}</button>
  </section>
}
