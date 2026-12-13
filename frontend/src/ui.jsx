import { text } from './site-text.js'
import { cloneElement, useId } from 'react'
import { formatTime } from './time.js'

export function QueryFeedback({ query, empty, emptyMessage = text("ui.nema_rezultata") }) {
  if (query.loading) return <p className="muted" role="status">{text("ui.ucitavanje")}</p>
  if (query.error) return <ErrorMessage error={query.error} />
  if (empty) return <p className="muted">{emptyMessage}</p>
  return null
}

export function ErrorMessage({ error }) {
  return error ? <p className="notice error" role="alert">{error.message}</p> : null
}

export function Field({ label, children, error, hint }) {
  const id = useId()
  const note = error || hint
  return <div className="field"><label htmlFor={id}>{label}</label>
    {cloneElement(children, { id, 'aria-invalid': error ? true : undefined, 'aria-describedby': note ? id + '-note' : undefined })}
    {note && <small id={id + '-note'} className={error ? 'field-error' : 'muted'}>{note}</small>}
  </div>
}

export function SlotPicker({ query, selected, onSelect }) {
  return (
    <fieldset className="slot-picker">
      <legend>{text("ui.slobodni_termini")}</legend>
      <QueryFeedback query={query} empty={query.data?.length === 0}
        emptyMessage={text("ui.za_ovaj_datum_nema_slobodnih_termina_odaberite_drugi_da")} />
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

export function Pagination({ page, hasMore, setPage }) {
  if (page === 0 && !hasMore) return null
  return <div className="pagination">
    <button type="button" className="button secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>{text("ui.prethodna")}</button>
    <span>{text("ui.stranica")}{page + 1}</span>
    <button type="button" className="button secondary" disabled={!hasMore} onClick={() => setPage(page + 1)}>{text("ui.sljedeca")}</button>
  </div>
}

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
