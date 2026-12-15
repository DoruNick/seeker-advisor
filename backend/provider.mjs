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

const fixed = new Map([
  ['/v1/global', '/global'],
  ['/v1/markets', '/coins/markets?vs_currency=usd&ids=bitcoin,ethereum,solana&price_change_percentage=24h,7d,30d,1y&sparkline=true'],
  ['/v1/movers', '/coins/top_gainers_losers?vs_currency=usd&duration=24h&top_coins=300'],
  ['/v1/ecosystem', '/coins/markets?vs_currency=usd&category=solana-ecosystem&per_page=100&price_change_percentage=1h,24h,7d,30d,1y'],
  ['/v1/trending', '/search/trending'],
  ['/v1/hot-pools', '/onchain/networks/solana/trending_pools?include=base_token,quote_token'],
  ['/v1/fx', '/exchange_rates']
])
const candles = {
  '1h':'minute?aggregate=1&limit=60', '24h':'minute?aggregate=15&limit=96',
  '7d':'hour?aggregate=1&limit=168', '30d':'hour?aggregate=4&limit=180',
  '90d':'day?aggregate=1&limit=90', '1y':'day?aggregate=1&limit=365'
}
export function route(path) {
  if (fixed.has(path)) return fixed.get(path)
  const coin = /^\/v1\/chart\/(bitcoin|ethereum|solana)\/(1|7|30|90|365)$/.exec(path)
  if (coin) return '/coins/' + coin[1] + '/market_chart?vs_currency=usd&days=' + coin[2]
  const movers = /^\/v1\/movers\/(1h|7d|30d|1y)$/.exec(path)
  if (movers) return '/coins/top_gainers_losers?vs_currency=usd&duration=' + movers[1] + '&top_coins=300'
  const days = /^\/v1\/cap\/(1|7|30|90|365)$/.exec(path)
  if (days) return '/global/market_cap_chart?days=' + days[1]
  const search = /^\/v1\/search\/([a-z0-9_-]{2,96})$/.exec(path)
  if (search) {
    // Canonical base16 keeps user text out of URL syntax and signature normalization.
    if (!/^(?:[0-9a-f]{2}){2,48}$/.test(search[1])) return null
    const term = new TextDecoder().decode(Uint8Array.from(search[1].match(/../g), h => parseInt(h,16)))
    if (!/^[\p{L}\p{N}.$ _-]{2,40}$/u.test(term) || term.trim() !== term) return null
    return '/onchain/search/pools?query=' + encodeURIComponent(term) + '&network=solana&include=base_token,quote_token'
  }
  const id = /^\/v1\/contract\/([a-z0-9][a-z0-9-]{0,80})$/.exec(path)
  if (id) return '/coins/' + id[1] + '?localization=false&tickers=false&market_data=false&community_data=false&developer_data=false&sparkline=false'
  const batch = /^\/v1\/(?:batch|watch|quotes)\/([a-zA-Z0-9,]{32,899})$/.exec(path)
  if (batch) {
    const mints = batch[1].split(',')
    if (mints.length > 20 || !mints.every(m => m.length >= 32 && m.length <= 44 && validMint(m))) return null
    if (path.startsWith('/v1/quotes/')) return '/onchain/simple/networks/solana/token_price/' +
      batch[1] + '?include_24hr_price_change=true&include_24hr_vol=true&include_total_reserve_in_usd=true&include_last_trade_timestamp=true'
    if (path.startsWith('/v1/watch/')) return '/onchain/simple/networks/solana/token_price/' +
      batch[1] + '?include_24hr_price_change=true'
    return '/onchain/networks/solana/tokens/multi/' + batch[1]
  }
  const history = /^\/v1\/history\/([a-zA-Z0-9]{32,44})\/(1h|24h|7d|30d|90d|1y)$/.exec(path)
  if (history && validMint(history[1]))
    return '/onchain/networks/solana/tokens/' + history[1] + '/ohlcv/' + candles[history[2]]
  const match = /^\/v1\/solana\/([a-zA-Z0-9]{32,44})\/(quote|info|pools|holders)$/.exec(path)
  if (!match || !validMint(match[1])) return null
  const [, mint, kind] = match
  if (kind === 'quote') return '/onchain/simple/networks/solana/token_price/' + mint +
    '?include_24hr_price_change=true&include_24hr_vol=true&include_total_reserve_in_usd=true&include_last_trade_timestamp=true'
  return '/onchain/networks/solana/tokens/' + mint + '/' + (kind === 'holders' ? 'top_holders' : kind)
}

export async function request(path, key, transport) {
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
  const data = JSON.parse(await new Blob(chunks).text())
  if (!data || typeof data !== 'object' || data.error || data.status?.error_code) return { status: 502 }
  const fetchedAt = Date.now()
  const payload = path.startsWith('/coins/') && path.includes('?localization=') ?
    { id: data.id, mint: data.platforms?.solana ?? null } :
    path.includes('/market_chart?') ? { prices: data.prices } : data
  const body = JSON.stringify({ fetchedAt: new Date(fetchedAt).toISOString(), data: payload })
  const ttl = /\/info$|\/search\/pools|\/ohlcv\/|market_cap_chart|market_chart|localization=|exchange_rates/.test(path) ? 300000 : 60000
  if (body.includes(key)) return { status: 502 }
  return { status: 200, body, expires: fetchedAt + ttl }
}
