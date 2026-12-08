/** JSON requests to the desktop server, including successful responses without a body. */
export async function api<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers)
  headers.set('Accept', 'application/json')
  headers.set('X-NEX-Client', 'webview')
  if (options.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json')
  const response = await fetch(path, { ...options, headers })
  if (!response.ok) {
    const problem = await response.json().catch(() => null)
    throw new Error(problem?.detail || problem?.message || problem?.error || `Request failed (${response.status})`)
  }
  const body = await response.text()
  return body ? JSON.parse(body) as T : undefined as T
}
