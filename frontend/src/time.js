// Rad s vremenom u zoni salona (Europe/Zagreb), neovisno o zoni preglednika: današnji datum, pretvorba
// lokalnog datuma i vremena u ISO zapis s pomakom te formatiranje za prikaz (hr-HR). Koristi Luxon.
import { text } from './site-text.js'
import { DateTime } from 'luxon'

export const salonZone = 'Europe/Zagreb'

export function today() {
  return DateTime.now().setZone(salonZone).toISODate()
}

export function salonDate(instant) {
  return DateTime.fromISO(instant).setZone(salonZone).toISODate()
}

export function nextDay(date) {
  return DateTime.fromISO(date).plus({ days: 1 }).toISODate()
}

// Vrijednost polja datetime-local (npr. 2026-12-15T10:00) tumači u zoni salona i vraća ISO s pomakom.
// Odbija vrijeme koje ne postoji (prelazak na ljetno vrijeme) i dvoznačno vrijeme (povratak na zimsko).
export function salonDateTime(value) {
  const local = DateTime.fromISO(value, { zone: salonZone })
  if (!local.isValid || local.toFormat("yyyy-MM-dd'T'HH:mm") !== value) {
    throw new Error(text('time.invalid_local_time'))
  }
  if (local.getPossibleOffsets().length > 1) {
    throw new Error(text('time.ambiguous_local_time'))
  }
  return local.toISO({ suppressMilliseconds: true })
}

const slotFormatter = new Intl.DateTimeFormat('hr-HR', {
  timeZone: salonZone, hour: '2-digit', minute: '2-digit',
})
const dateFormatter = new Intl.DateTimeFormat('hr-HR', { timeZone: salonZone, dateStyle: 'medium' })
const dateTimeFormatter = new Intl.DateTimeFormat('hr-HR', {
  timeZone: salonZone, dateStyle: 'medium', timeStyle: 'short',
})

export const formatTime = (instant) => slotFormatter.format(new Date(instant))
export const formatDate = (instant) => dateFormatter.format(new Date(instant))
export const formatDateTime = (instant) => dateTimeFormatter.format(new Date(instant))
export const formatPrice = (price) =>
  new Intl.NumberFormat('hr-HR', { style: 'currency', currency: 'EUR' }).format(price)
