import { createServer } from 'node:http'

const alphabet = '123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz'
function validMint(value) {
  let n = 0n
  for (const c of value) {
    const digit = alphabet.indexOf(c)
    if (digit < 0) return false
    n = n * 58n + BigInt(digit)
  }
  const bytes = n === 0n ? 0 : Math.ceil(n.toString(16).length / 2)
  return value.match(/^1*/)[0].length + bytes === 32
}

function route(path) {
  if (path === '/v1/global') return '/global'
  if (path === '/v1/markets') return '/coins/markets?vs_currency=usd&ids=bitcoin,ethereum,solana&price_change_percentage=24h,7d'
  const match = /^\/v1\/solana\/([a-zA-Z0-9]{32,44})\/(quote|info|pools|holders)$/.exec(path)
  if (!match || !validMint(match[1])) return null
  const [, mint, kind] = match
  if (kind === 'quote') return '/onchain/simple/networks/solana/token_price/' + mint +
    '?include_24hr_price_change=true&include_24hr_vol=true&include_total_reserve_in_usd=true&include_last_trade_timestamp=true'
  return '/onchain/networks/solana/tokens/' + mint + '/' + (kind === 'holders' ? 'top_holders' : kind)
}

async function request(path, key, transport) {
  const response = await transport('https://pro-api.coingecko.com/api/v3' + path, {
    headers: { accept: 'application/json', 'x-cg-pro-api-key': key },
    redirect: 'error', signal: AbortSignal.timeout(8000)
  })
  if (!response.ok || !response.headers.get('content-type')?.includes('application/json')) {
    await response.body?.cancel()
    return { status: [404, 429].includes(response.status) ? response.status : 502 }
  }
  const chunks = []
  let size = 0
  for await (const chunk of response.body) {
    size += chunk.length
    if (size > 512 * 1024) return { status: 502 }
    chunks.push(chunk)
  }
  const data = JSON.parse(Buffer.concat(chunks).toString())
  if (!data || typeof data !== 'object' || data.error || data.status?.error_code) return { status: 502 }
  const fetchedAt = Date.now()
  const body = JSON.stringify({ fetchedAt: new Date(fetchedAt).toISOString(), data })
  if (body.includes(key)) return { status: 502 }
  return { status: 200, body, expires: fetchedAt + 60000 }
}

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
