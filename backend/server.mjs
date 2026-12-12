import { createServer } from 'node:http'

import { route, request } from './provider.mjs'

export function gateway(key, transport = fetch) {
  const cache = new Map()
  const pending = new Map()
  const calls = []
  return createServer(async (req, res) => {
    res.setHeader('Content-Type', 'application/json')
    res.setHeader('X-Content-Type-Options', 'nosniff')
    res.setHeader('Cache-Control', 'no-store')
    function send(status, body = '{"error":"Request unavailable"}') {
      res.writeHead(status)
      res.end(body)
    }
    if (req.method !== 'GET') return send(405)
    if (req.url === '/health') return send(200, '{"status":"up"}')
    const path = route(req.url)
    if (!path) return send(404)
    if (!key?.trim()) return send(503)
    const now = Date.now()
    const hit = cache.get(path)
    if (hit?.expires > now) return send(200, hit.body)
    if (!pending.has(path)) {
      while (calls.length && calls[0] <= now - 86400000) calls.shift()
      if (calls.length >= 500 || calls.at(-20) > now - 60000 || pending.size >= 4) return send(429)
      calls.push(now)
      pending.set(path, request(path, key, transport)
        .catch(() => ({ status: 502 }))
        .finally(() => pending.delete(path)))
    }
    const result = await pending.get(path)
    if (result.status === 200) {
      cache.set(path, result)
      if (cache.size > 64) cache.delete(cache.keys().next().value)
    }
    send(result.status, result.body)
  })
}

if (import.meta.main) {
  gateway(process.env.COINGECKO_API_KEY).listen(8787, '127.0.0.1')
}
