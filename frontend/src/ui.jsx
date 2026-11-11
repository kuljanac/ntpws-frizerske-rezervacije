import { cloneElement, useId } from 'react'
import { formatTime } from './time.js'

export function QueryFeedback({ query, empty, emptyMessage = 'Nema rezultata.' }) {
  if (query.loading) return <p className="muted" role="status">Učitavanje…</p>
  if (query.error) return <ErrorMessage error={query.error} />
  if (empty) return <p className="muted">{emptyMessage}</p>
  return null
}

export function ErrorMessage({ error }) {
  return error ? <p className="notice error" role="alert">{error.message}</p> : null
}

export function Field({ label, children }) {
  const id = useId()
  return <div className="field"><label htmlFor={id}>{label}</label>{cloneElement(children, { id })}</div>
}

export function SlotPicker({ query, selected, onSelect }) {
  return (
    <fieldset className="slot-picker">
      <legend>Slobodni termini</legend>
      <QueryFeedback query={query} empty={query.data?.length === 0}
        emptyMessage="Za ovaj datum nema slobodnih termina. Odaberite drugi datum." />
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
    <button type="button" className="button secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>
      Prethodna
    </button>
    <span>Stranica {page + 1}</span>
    <button type="button" className="button secondary" disabled={!hasMore} onClick={() => setPage(page + 1)}>
      Sljedeća
    </button>
  </div>
}

export function EmployeeSelect({ employees, value, onChange, activeOnly = false }) {
  return <Field label="Frizer">
    <select required value={value} onChange={(event) => onChange(event.target.value)}>
      <option value="">Odaberite frizera</option>
      {employees.filter((employee) => !activeOnly || employee.active).map((employee) =>
        <option key={employee.id} value={employee.id}>{employee.displayName}</option>
      )}
    </select>
  </Field>
}
