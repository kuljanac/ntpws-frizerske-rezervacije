// Zajedničke komponente sučelja: stanje učitavanja i pogreške, polje obrasca s porukom provjere, gumb s
// prozorom za potvrdu, odabir termina, straničenje i odabir frizera.
import { text } from './site-text.js'
import { cloneElement, useId, useRef, useState } from 'react'
import { formatDate, formatTime } from './time.js'

// Za rezultat useQuery prikazuje učitavanje, pogrešku ili poruku da nema rezultata; inače ništa.
export function QueryFeedback({ query, empty, emptyMessage = text("ui.nema_rezultata") }) {
  if (query.loading) return <p className="muted" role="status">{text("ui.ucitavanje")}</p>
  if (query.error) return <ErrorMessage error={query.error} />
  if (empty) return <p className="muted">{emptyMessage}</p>
  return null
}

export function ErrorMessage({ error }) {
  return error ? <p className="notice error" role="alert">{error.message}</p> : null
}

/**
 * Polje obrasca s oznakom i porukom ispod polja. Djetetu (input, select, textarea) dodaje id, aria-invalid
 * i aria-describedby. Umjesto preglednikova oblačića (onInvalid + preventDefault) prikazuje poruku iz
 * site_text i fokusira prvo neispravno polje u obrascu; poruka se osvježava dok korisnik ispravlja unos.
 * Prop error služi za pogreške koje postavi komponenta (npr. provjera lozinke ili 409 s poslužitelja).
 */
export function Field({ label, children, error, hint }) {
  const id = useId()
  const [invalid, setInvalid] = useState('')
  const message = error || invalid
  const note = message || hint
  return <div className="field"><label htmlFor={id}>{label}</label>
    {cloneElement(children, {
      id, 'aria-invalid': message ? true : undefined, 'aria-describedby': note ? id + '-note' : undefined,
      onInvalid: (event) => {
        event.preventDefault()
        setInvalid(validationText(event.target))
        const first = event.target.form?.querySelector('input:invalid, select:invalid, textarea:invalid')
        if (first === event.target) first.focus()
      },
      onInput: (event) => {
        if (invalid) setInvalid(event.target.validity.valid ? '' : validationText(event.target))
      },
    })}
    {note && <small id={id + '-note'} className={message ? 'field-error' : 'muted'}>{note}</small>}
  </div>
}

// Prevodi stanje HTML5 provjere polja (element.validity) u poruku iz site_text.
function validationText(element) {
  const { validity } = element
  if (validity.valueMissing) {
    if (element.tagName === 'SELECT') return text("ui.odaberite_jednu_od_ponudenih_mogucnosti")
    return text(element.type === 'file' ? "ui.odaberite_datoteku" : "ui.ispunite_ovo_polje")
  }
  if (validity.typeMismatch && element.type === 'email') return text("auth.unesite_valjanu_e_mail_adresu")
  const limit = (value) => element.type === 'date' ? formatDate(value) : value
  if (validity.rangeUnderflow) return text("ui.najmanja_dopustena_vrijednost") + limit(element.min)
  if (validity.rangeOverflow) return text("ui.najveca_dopustena_vrijednost") + limit(element.max)
  return text("ui.unesite_valjanu_vrijednost")
}

// Gumb koji umjesto window.confirm otvara modalni <dialog> s pitanjem i detaljem zapisa. onConfirm se
// poziva tek nakon potvrde; Odustani ili klik izvan prozora zatvaraju ga bez akcije.
export function ConfirmButton({ question, detail, onConfirm, className, disabled, children }) {
  const dialog = useRef(null)
  const titleId = useId()
  const close = () => dialog.current.close()
  return <>
    <button type="button" className={className} disabled={disabled} onClick={() => dialog.current.showModal()}>
      {children}
    </button>
    <dialog ref={dialog} className="confirm-dialog" aria-labelledby={titleId}
      onClick={(event) => { if (event.target === event.currentTarget) close() }}>
      <div className="stack">
        <h2 id={titleId}>{question}</h2>
        {detail && <p className="muted">{detail}</p>}
        <div className="actions">
          <button type="button" className="button secondary" onClick={close}>{text("admin.odustani")}</button>
          <button type="button" className={className.split(' ').includes('danger') ? 'button danger' : 'button'}
            onClick={() => { close(); onConfirm() }}>{children}</button>
        </div>
      </div>
    </dialog>
  </>
}

// Slobodni termini (rezultat useQuery) kao gumbi; odabrani ima aria-pressed. Ako za dan nema termina,
// nudi gumb za sljedeći dan (onNextDay). Koriste ga obrazac rezervacije i promjena termina.
export function SlotPicker({ query, selected, onSelect, onNextDay }) {
  return (
    <fieldset className="slot-picker">
      <legend>{text("ui.slobodni_termini")}</legend>
      <QueryFeedback query={query} empty={query.data?.length === 0}
        emptyMessage={text("ui.za_ovaj_datum_nema_slobodnih_termina_odaberite_drugi_da")} />
      {onNextDay && query.data?.length === 0 && <button type="button" className="button secondary small"
        onClick={onNextDay}>{text("ui.prikazi_sljedeci_dan")}</button>}
      <div className="slots">
        {query.data?.map(({ startsAt, endsAt }) => (
          <button key={startsAt} type="button" className="slot" aria-pressed={selected === startsAt}
            onClick={() => onSelect(startsAt)} title={formatTime(startsAt) + ' – ' + formatTime(endsAt)}>
            {formatTime(startsAt)}
          </button>
        ))}
      </div>
    </fieldset>
  )
}

// Prethodna i sljedeća stranica; hasMore dolazi iz odgovora API-ja ({ items, hasMore }).
export function Pagination({ page, hasMore, setPage }) {
  if (page === 0 && !hasMore) return null
  return <div className="pagination">
    <button type="button" className="button secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>{text("ui.prethodna")}</button>
    <span>{text("ui.stranica")}{page + 1}</span>
    <button type="button" className="button secondary" disabled={!hasMore} onClick={() => setPage(page + 1)}>{text("ui.sljedeca")}</button>
  </div>
}

// Padajući izbornik frizera; activeOnly skriva deaktivirane frizere (koristi se u administraciji).
export function EmployeeSelect({ employees, value, onChange, activeOnly = false }) {
  return <Field label={text("ui.frizer")}>
    <select required value={value} onChange={(event) => onChange(event.target.value)}>
      <option value="">{text("ui.odaberite_frizera")}</option>
      {employees.filter((employee) => !activeOnly || employee.active).map((employee) =>
        <option key={employee.id} value={employee.id}>{employee.displayName}</option>
      )}
    </select>
  </Field>
}
