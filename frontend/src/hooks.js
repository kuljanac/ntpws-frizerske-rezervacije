// Zajedničke React kuke: useQuery za dohvat podataka s API-ja i useAction za akcije koje mijenjaju podatke.
import { useEffect, useState } from 'react'
import { api } from './api.js'

/**
 * Dohvaća podatke s API-ja i vraća { loading: true }, { data } ili { error }; bez putanje (null) ne
 * dohvaća ništa i vraća {}. Ponovni dohvat pokreće promjena putanje, metode, tijela ili revision
 * (komponenta poveća revision nakon izmjene). Tijelo se uspoređuje kao JSON tekst, pa novi objekt s
 * istim sadržajem ne šalje novi zahtjev. Stari zahtjev se prekida (AbortController), a rezultat se
 * prikazuje samo ako pripada trenutnim parametrima, pa spori stari odgovor ne može prebrisati noviji.
 */
export function useQuery(path, { revision = 0, method, body } = {}) {
  const [result, setResult] = useState(null)
  const payload = body === undefined ? undefined : JSON.stringify(body)

  useEffect(() => {
    if (!path) return
    const controller = new AbortController()
    const key = { path, revision, method, payload }
    api(path, {
      signal: controller.signal, method,
      body: payload === undefined ? undefined : JSON.parse(payload),
    })
      .then((data) => {
        if (!controller.signal.aborted) setResult({ ...key, data })
      })
      .catch((error) => {
        if (!controller.signal.aborted) setResult({ ...key, error })
      })
    return () => controller.abort()
  }, [path, revision, method, payload])

  if (!path) return {}
  if (result?.path !== path || result.revision !== revision ||
      result.method !== method || result.payload !== payload) return { loading: true }
  return result
}

// Pokreće asinkronu akciju (spremanje, brisanje) i prati stanje: pending dok traje, error ako ne uspije.
// Komponente pending koriste za onemogućavanje gumba, a error prikazuju komponentom ErrorMessage.
export function useAction() {
  const [state, setState] = useState({})
  async function run(task) {
    setState({ pending: true })
    try {
      await task()
      setState({})
    } catch (error) {
      setState({ error })
    }
  }
  return { ...state, run }
}
