import { DurableObject } from 'cloudflare:workers'
import { route, request } from './provider.mjs'

const bytes = s => new TextEncoder().encode(s)
const decode = s => Uint8Array.from(atob(s), c => c.charCodeAt(0))
const day = 86400000
const response = (status, data = {}) => Response.json(data, {
  status, headers: { 'cache-control': 'no-store', 'x-content-type-options': 'nosniff' }
})
const validCode = s => /^[A-Za-z0-9_-]{32,64}$/.test(s ?? '')

async function authenticate(req, env, url, enroll) {
  const get = name => req.headers.get('x-sa-' + name) ?? ''
  const id = get('key'), time = get('time'), nonce = get('nonce')
  if (id.length !== 124 || get('signature').length !== 88 ||
      !/^\d{13}$/.test(time) || Math.abs(Date.now() - Number(time)) > 60000 ||
      !/^[a-f0-9]{32}$/.test(nonce)) return
  const raw = decode(id)
  const key = await crypto.subtle.importKey('spki', raw,
    { name: 'ECDSA', namedCurve: 'P-256' }, true, ['verify'])
  // Canonical identity prevents alternate encodings bypassing per-key limits.
  if (btoa(String.fromCharCode(...new Uint8Array(await crypto.subtle.exportKey('spki', key)))) !== id) return
  const message = bytes(['SA1', url.host, req.method, url.pathname, time, nonce, id].join('\n'))
  if (!await crypto.subtle.verify({name:'ECDSA', hash:'SHA-256'}, key, decode(get('signature')), message)) return
  let role
  if (enroll) {
    if (get('proof').length !== 44) return
    for (const name of ['JURY_CODE', 'OWNER_CODE']) {
      if (!validCode(env[name])) continue
      const secret = await crypto.subtle.importKey('raw', bytes(env[name]),
        {name:'HMAC', hash:'SHA-256'}, false, ['verify'])
      if (await crypto.subtle.verify('HMAC', secret, decode(get('proof')), message)) role = name
    }
    if (!role) return
  }
  return { id, nonce, role, time: Number(time), path: url.pathname }
}

export default {
  async fetch(req, env) {
    const url = new URL(req.url)
    if (url.protocol !== 'https:' || url.search || (req.body && req.headers.get('content-length') !== '0')) return response(400)
    if (url.pathname === '/health') return response(200, {status:'up'})
    const enroll = url.pathname === '/v1/enroll'
    if (req.method !== (enroll ? 'POST' : 'GET') || (!enroll && !route(url.pathname))) return response(404)
    if (!env.COINGECKO_API_KEY?.trim() || (!validCode(env.JURY_CODE) && !validCode(env.OWNER_CODE)) ||
        env.JURY_CODE === env.OWNER_CODE) return response(503)
    const auth = await authenticate(req, env, url, enroll).catch(() => null)
    if (!auth) return response(401)
    try {
      return await env.BUDGET.getByName('global').handle(auth)
    } catch { return response(503) }
  }
}

export class Budget extends DurableObject {
  pending = new Map()
  constructor(ctx, env) {
    super(ctx, env)
    const sql = ctx.storage.sql
    this.run = (q, ...args) => sql.exec(q, ...args)
    this.run(`CREATE TABLE IF NOT EXISTS devices(id TEXT PRIMARY KEY, epoch TEXT);
      CREATE TABLE IF NOT EXISTS events(id TEXT, nonce TEXT, t INTEGER, PRIMARY KEY(id,nonce));
      CREATE INDEX IF NOT EXISTS device_time ON events(id,t);
      CREATE INDEX IF NOT EXISTS event_time ON events(t);
      CREATE TABLE IF NOT EXISTS calls(t INTEGER, jury INTEGER);
      CREATE INDEX IF NOT EXISTS call_time ON calls(t);
      CREATE TABLE IF NOT EXISTS daily(bucket INTEGER PRIMARY KEY, total INTEGER, jury INTEGER);
      CREATE TABLE IF NOT EXISTS cache(path TEXT PRIMARY KEY, expires INTEGER, body TEXT);
      CREATE TABLE IF NOT EXISTS campaign(epoch TEXT PRIMARY KEY, started INTEGER)`)
  }

  async handle({id, nonce, role, time, path}) {
    const epochs = {}
    for (const name of ['JURY_CODE', 'OWNER_CODE']) {
      if (validCode(this.env[name])) epochs[name] = btoa(String.fromCharCode(
        ...new Uint8Array(await crypto.subtle.digest('SHA-256', bytes(name + this.env[name])))))
    }
    const now = Date.now()
    const run = this.run
    const first = (...a) => run(...a).toArray()[0]
    if (Math.abs(now - time) > 60000) return response(401)
    const previous = first('SELECT epoch FROM devices WHERE id=?', id)?.epoch
    const epoch = role ? epochs[role] : previous
    const jury = epoch === epochs.JURY_CODE
    if (!epoch || (!jury && epoch !== epochs.OWNER_CODE)) return response(403)
    if (jury) {
      const start = first('SELECT started FROM campaign WHERE epoch=?', epoch)?.started ?? now
      if (now >= start + 30 * day) return response(403)
      if (role) run('INSERT OR IGNORE INTO campaign VALUES(?,?)', epoch, now)
    }
    if (role && previous !== epoch) {
      if (previous === epochs.OWNER_CODE && previous) return response(403)
      if (first('SELECT count(*) n FROM devices WHERE epoch=?', epoch).n >= (jury ? 40 : 1)) return response(429)
    }
    // Synchronous SQLite operations reserve capacity before any external await.
    run('DELETE FROM events WHERE t <= ?', now - day)
    if (first('SELECT 1 FROM events WHERE id=? AND nonce=?', id, nonce)) return response(409)
    const count = since => first('SELECT count(*) n FROM events WHERE id=? AND t>?', id, since).n
    if (count(now-60000) >= 20 || count(now-day) >= (jury ? 100 : 500)) return response(429)
    run('INSERT INTO events VALUES(?,?,?)', id, nonce, now)
    if (role) {
      run('INSERT OR REPLACE INTO devices VALUES(?,?)', id, epoch)
      return response(200, {authorized:true})
    }
    const hit = first('SELECT body FROM cache WHERE path=? AND expires>?', path, now)
    if (hit) return response(200, { ...JSON.parse(hit.body), cached: true })
    let task = this.pending.get(path)
    if (!task) {
      // Keep exact minute/day windows and count the current UTC day plus
      // 31 prior days conservatively without scanning thousands of rows.
      const bucket = Math.floor(now/day)
      run('DELETE FROM calls WHERE t <= ?', now - day)
      run('DELETE FROM daily WHERE bucket < ?', bucket - 31)
      const month = first('SELECT sum(total) total, sum(jury) jury FROM daily')
      const calls = (since, onlyJury = false) => first(
        'SELECT count(*) n FROM calls WHERE t>?' + (onlyJury ? ' AND jury=1' : ''), since).n
      if (this.pending.size >= 4 || calls(now-60000) >= 20 || calls(now-day) >= 500 ||
          month.total >= 9000 || (jury && (calls(now-day,true) >= 400 ||
          month.jury >= 7500))) return response(429)
      this.ctx.storage.transactionSync(() => {
        run('INSERT INTO calls VALUES(?,?)', now, Number(jury))
        run(`INSERT INTO daily VALUES(?,1,?) ON CONFLICT(bucket)
          DO UPDATE SET total=total+1, jury=jury+excluded.jury`, bucket, Number(jury))
      })
      task = request(route(path), this.env.COINGECKO_API_KEY,
        (url, options) => fetch(url, { ...options, redirect: 'manual' }))
        .then(result => {
          if (result.status === 200) {
            run('DELETE FROM cache WHERE expires<=?', Date.now())
            run('INSERT OR REPLACE INTO cache VALUES(?,?,?)', path, result.expires, result.body)
          }
          return result
        }).catch(() => ({status:502})).finally(() => this.pending.delete(path))
      this.pending.set(path, task)
    }
    const result = await task
    return response(result.status, result.body ? JSON.parse(result.body) : {})
  }
}
