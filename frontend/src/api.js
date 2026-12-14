// Komunikacija s backendom: funkcija api() za sve pozive na /api, CSRF token iz kolačića, poruke
// pogrešaka po HTTP statusu i pomoćne funkcije za query parametre i privatnu poveznicu rezervacije.
import { text } from './site-text.js'
// Poruke po HTTP statusu kad poslužitelj ne pošalje vlastitu. Funkcija je zato da se tekstovi čitaju
// tek nakon što su učitani iz /api/site-text.
const errors = () => ({
  400: text("api.provjerite_unesene_podatke"),
  401: text("api.prijava_nije_valjana_provjerite_e_mail_i_lozinku"),
  403: text("api.nemate_pristup_ovoj_stranici"),
  404: text("api.zapis_nije_pronaden"),
  409: text("api.podaci_su_se_promijenili_osvjezite_prikaz_i_pokusajte_p"),
  410: text("api.poveznica_je_istekla_ili_rezervacija_vise_nije_aktivna"),
  413: text("api.slika_smije_imati_najvise_2_mb"),
  415: text("api.odaberite_valjanu_jpeg_ili_png_sliku"),
})

// Pogreška API-ja s HTTP statusom, da komponente mogu reagirati na pojedini status (npr. 409 zauzet termin).
export class ApiError extends Error {
  constructor(status, message) {
    super(message || errors()[status] || text("api.dogodila_se_pogreska_pokusajte_ponovno"))
    this.status = status
  }
}

// Fired when the server no longer accepts the session (logout elsewhere, deactivation, password change).
export const SESSION_ENDED = 'salon:session-ended'

// Čita kolačić XSRF-TOKEN. Kolačić namjerno nije HttpOnly upravo da bi ga ovaj kod mogao pročitati.
function csrfToken() {
  const cookie = document.cookie.split('; ').find((item) => item.startsWith('XSRF-TOKEN='))
  return cookie ? decodeURIComponent(cookie.slice('XSRF-TOKEN='.length)) : ''
}

// Osigurava CSRF token prije zahtjeva koji mijenja podatke: ako kolačića nema (npr. odmah nakon odjave),
// poziv GET /api/auth/csrf ga postavlja.
// The backend sets XSRF-TOKEN on every response; after logout the cookie is gone until the next request.
async function ensureCsrfToken() {
  if (!csrfToken()) await fetch('/api/auth/csrf', { credentials: 'same-origin', cache: 'no-store' })
  return csrfToken()
}

/**
 * Jedina funkcija preko koje React razgovara s backendom. Šalje JSON (ili FormData za sliku), kolačić
 * sesije (credentials: 'same-origin') i, za sve metode osim GET, zaglavlje X-XSRF-TOKEN.
 * Prekinut zahtjev (AbortController) prosljeđuje se nepromijenjen, a pogreška mreže postaje općenita
 * poruka. Neuspješan status baca ApiError s porukom poslužitelja (ili zadanom za taj status); 401 (osim kod same prijave) javlja
 * aplikaciji događajem SESSION_ENDED da sesija više ne vrijedi. asImage: true vraća Blob umjesto JSON-a.
 */
export async function api(path, { method = 'GET', body, signal, asImage = false } = {}) {
  const headers = {
    Accept: asImage ? 'image/png, image/jpeg, application/json' : 'application/json',
    'X-Requested-With': 'XMLHttpRequest',
  }
  const multipart = body instanceof FormData
  if (body !== undefined && !multipart) headers['Content-Type'] = 'application/json'
  let response
  try {
    if (method !== 'GET') headers['X-XSRF-TOKEN'] = await ensureCsrfToken()
    response = await fetch('/api' + path, {
      method, headers, signal, credentials: 'same-origin', cache: 'no-store',
      body: body === undefined || multipart ? body : JSON.stringify(body),
    })
  } catch (error) {
    if (error.name === 'AbortError') throw error
    throw new Error(text('api.unavailable'))
  }

  if (response.ok && asImage) return response.blob()
  const result = response.headers.get('content-type')?.includes('application/json')
    ? await response.json() : null
  if (!response.ok) {
    if (response.status === 401 && path !== '/auth/login') window.dispatchEvent(new Event(SESSION_ENDED))
    throw new ApiError(response.status, result?.message)
  }
  return result
}

// Dodaje query parametre putanji i preskače prazne vrijednosti, pa prazan filtar ne ide u URL.
export function withQuery(path, params) {
  const query = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') query.set(key, value)
  }
  return query.size ? path + '?' + query : path
}

// Iz zalijepljene poveznice (…/upravljanje#token=…) ili samog tokena izvlači token od 43 znaka; inače ''.
export function tokenFromLink(value) {
  const input = value.trim()
  if (/^[A-Za-z0-9_-]{43}$/.test(input)) return input
  try {
    const url = new URL(input)
    const token = new URLSearchParams(url.hash.slice(1)).get('token')
    return token && /^[A-Za-z0-9_-]{43}$/.test(token) ? token : ''
  } catch {
    return ''
  }
}
