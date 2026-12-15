import test from 'node:test'
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { randomUUID } from 'node:crypto'
import { gateway } from './server.mjs'

const secret = randomUUID()
const mint = 'So11111111111111111111111111111111111111112'
async function client(t, transport, key = secret) {
  const server = gateway(key, transport).listen(0, '127.0.0.1')
  await once(server, 'listening')
  t.after(() => server.close())
  return (path, method = 'GET') => fetch('http://127.0.0.1:' + server.address().port + path, { method })
}

test('no provider access without configuration', async t => {
  const get = await client(t, () => assert.fail(), '')
  assert.equal((await get('/health')).status, 200)
  assert.equal((await get('/v1/global')).status, 503)
})

test('only allowlisted GET requests with valid 32-byte addresses pass', async t => {
  let calls = 0
  const get = await client(t, () => { calls++ })
  for (const path of ['/v1/global?url=example.com', '/v1/solana/' + '1'.repeat(44) + '/quote',
    '/v1/solana/' + '0'.repeat(32) + '/quote', '/v1/solana/' + mint + '/unknown']) {
    assert.equal((await get(path)).status, 404)
  }
  assert.equal((await get('/v1/global', 'POST')).status, 405)
  assert.equal(calls, 0)
})

test('fixed upstream, header-only secret, coalescing and cache', async t => {
  let calls = 0
  const get = await client(t, async (url, opts) => {
    calls++
    assert.equal(new URL(url).origin, 'https://pro-api.coingecko.com')
    assert.ok(!url.includes(secret))
    assert.equal(opts.redirect, 'error')
    assert.equal(opts.headers['x-cg-pro-api-key'], secret)
    return Response.json({})
  })
  for (const path of ['/v1/global', '/v1/markets', ...['quote','holders','info','pools'].map(k => '/v1/solana/' + mint + '/' + k)]) {
    const responses = await Promise.all([get(path), get(path)])
    for (const res of responses) {
      assert.equal(res.status, 200)
      assert.ok(!(await res.text()).includes(secret))
    }
    assert.equal((await get(path)).status, 200)
  }
  assert.equal(calls, 6)
})

test('no sensitive details in failures and no caching of errors', async t => {
  const responses = [Response.json({ detail: secret }), new Response(secret, { status: 401 }),
    new Response(secret, { status: 429 }), Response.json({ text: 'a'.repeat(524288) })]
  const get = await client(t, () => responses.shift())
  for (const expected of [502, 502, 429, 502]) {
    const res = await get('/v1/global')
    assert.equal(res.status, expected)
    assert.ok(!(await res.text()).includes(secret))
  }
})

test('throttle repeated upstream failures', async t => {
  let calls = 0
  const get = await client(t, () => { calls++; throw Error(secret) })
  for (let i = 0; i < 20; i++) assert.equal((await get('/v1/global')).status, 502)
  assert.equal((await get('/v1/global')).status, 429)
  assert.equal(calls, 20)
})

test('search, chart and batch routes keep provider arguments bounded', async () => {
  const {route, request} = await import('./provider.mjs')
  assert.match(route('/v1/search/736f6c'),/query=sol&network=solana/)
  assert.match(route('/v1/history/'+mint+'/7d'),/ohlcv\/hour.*168/)
  assert.match(route('/v1/batch/'+mint), /tokens\/multi/)
  for(const path of ['cap/2','search/61','search/6126','contract/../key','batch/'+mint+',bad',
    'history/'+mint+'/max','history/'+mint+'/1h?limit=999','batch/'+Array(21).fill(mint).join(',')])
    assert.equal(route('/v1/'+path),null)
  for(const path of ['global','markets','cap/365','fx','movers','ecosystem','trending','hot-pools'])
    assert.ok(route('/v1/'+path))
  const result = await request(route('/v1/contract/usd-coin'),secret,async () =>
    Response.json({id:'usd-coin',platforms:{solana:mint},links:['unused']}))
  assert.deepEqual(JSON.parse(result.body).data,{id:'usd-coin',mint})
})

test('watch quotes include daily change and restrict batch size', async t => {
  const { route } = await import('./provider.mjs')
  assert.equal(route('/v1/watch/' + mint), '/onchain/simple/networks/solana/token_price/' + mint + '?include_24hr_price_change=true')
  assert.equal(route('/v1/watch/' + Array(21).fill(mint).join(',')), null)
  assert.equal(route('/v1/batch/' + mint + ',invalid'), null)
  assert.equal(route('/v1/search/736f6c'), '/onchain/search/pools?query=sol&network=solana&include=base_token,quote_token')
  assert.equal(route('/v1/search/612f62'), null)
  for (const interval of ['1h','24h','7d','30d'])
    assert.match(route('/v1/history/' + mint + '/' + interval), /ohlcv/)
})

test('only approved major histories, candle periods and ranking windows', async () => {
  const { route } = await import('./provider.mjs')
  for (const id of ['bitcoin','ethereum','solana']) for (const days of [1,7,30,90,365])
    assert.equal(route('/v1/chart/'+id+'/'+days), '/coins/'+id+'/market_chart?vs_currency=usd&days='+days)
  for (const p of ['chart/other/365','chart/solana/5','movers/90d','movers/7d?x=1','chart/bitcoin/365/'])
    assert.equal(route('/v1/'+p), null)
  for (const p of ['1h','7d','30d','1y']) assert.ok(route('/v1/movers/'+p).includes('duration='+p+'&top_coins=300'))
  assert.match(route('/v1/history/'+mint+'/1y'), /day.*365/)
  assert.match(route('/v1/history/'+mint+'/90d'), /day.*90/)
})
