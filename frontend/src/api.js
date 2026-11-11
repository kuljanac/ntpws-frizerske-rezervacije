const errors = {
  400: 'Provjerite unesene podatke.',
  401: 'Prijava nije valjana. Provjerite e-mail i lozinku.',
  403: 'Nemate pristup ovoj stranici.',
  404: 'Zapis nije pronađen.',
  409: 'Podaci su se promijenili. Osvježite prikaz i pokušajte ponovno.',
  410: 'Poveznica je istekla ili rezervacija više nije aktivna.',
}

export class ApiError extends Error {
  constructor(status, message) {
    super(message || errors[status] || 'Dogodila se pogreška. Pokušajte ponovno.')
    this.status = status
  }
}

export function basicAuth(email, password) {
  const bytes = new TextEncoder().encode(email.trim() + ':' + password)
  return 'Basic ' + btoa(String.fromCharCode(...bytes))
}

export async function api(path, { method = 'GET', body, auth, signal } = {}) {
  const headers = { Accept: 'application/json' }
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (auth) {
    headers.Authorization = auth
    headers['X-Requested-With'] = 'XMLHttpRequest'
  }
  let response
  try {
    response = await fetch('/api' + path, {
      method, headers, signal, credentials: 'omit', cache: 'no-store',
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch (error) {
    if (error.name === 'AbortError') throw error
    throw new Error('Poslužitelj nije dostupan. Pokušajte ponovno.')
  }

  const result = response.headers.get('content-type')?.includes('application/json')
    ? await response.json() : null
  if (!response.ok) throw new ApiError(response.status, result?.message)
  return result
}

export function withQuery(path, params) {
  const query = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') query.set(key, value)
  }
  return query.size ? path + '?' + query : path
}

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
