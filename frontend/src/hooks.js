import { useEffect, useState } from 'react'
import { api } from './api.js'

export function useQuery(path, { auth, revision = 0, method, body } = {}) {
  const [result, setResult] = useState(null)
  const payload = body === undefined ? undefined : JSON.stringify(body)

  useEffect(() => {
    if (!path) return
    const controller = new AbortController()
    const key = { path, auth, revision, method, payload }
    api(path, {
      auth, signal: controller.signal, method,
      body: payload === undefined ? undefined : JSON.parse(payload),
    })
      .then((data) => {
        if (!controller.signal.aborted) setResult({ ...key, data })
      })
      .catch((error) => {
        if (!controller.signal.aborted) setResult({ ...key, error })
      })
    return () => controller.abort()
  }, [path, auth, revision, method, payload])

  if (!path) return {}
  if (result?.path !== path || result.auth !== auth || result.revision !== revision ||
      result.method !== method || result.payload !== payload) return { loading: true }
  return result
}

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
