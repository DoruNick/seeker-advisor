import test from 'node:test'
import assert from 'node:assert/strict'
import { generateKeyPairSync, randomBytes, sign, createHmac } from 'node:crypto'
import { Miniflare } from 'miniflare'

const host = 'seeker-advisor.test.workers.dev'
const random = () => randomBytes(24).toString('hex')
const bindings = { COINGECKO_API_KEY: random(), JURY_CODE: random(), OWNER_CODE: random() }
const device = () => generateKeyPairSync('ec', { namedCurve:'prime256v1' })
const enroll = '/v1/enroll'
function signed(keys, path, code, timestamp = Date.now(), wallet="", proof="") {
  const id = keys.publicKey.export({format:'der',type:'spki'}).toString('base64')
  const nonce = randomBytes(16).toString('hex')
  const method = code ? 'POST' : 'GET'
  const msg = Buffer.from(['SA1', host, method, path, timestamp, nonce, id,...(path.startsWith('/v2/')?[wallet,proof]:[])].join('\n'))
  const headers = {
    'x-sa-wallet':wallet,'x-sa-wallet-proof':proof,'x-sa-key': id, 'x-sa-nonce': nonce, 'x-sa-time': String(timestamp),
    'x-sa-signature': sign('sha256', msg, {key:keys.privateKey,dsaEncoding:'ieee-p1363'}).toString('base64')
  }
  if (code) headers['x-sa-proof'] = createHmac('sha256', code).update(msg).digest('base64')
  return {method, headers}
}

async function setup(t, config = bindings) {
  let calls = 0
  const options = {
    modules:true, scriptPath:'backend/worker.mjs', compatibilityDate:'2026-06-01',
    durableObjects:{BUDGET:{className:'Budget',useSQLite:true}},
    bindings:config,
    outboundService: async req => {
      calls++
      assert.equal(new URL(req.url).origin, 'https://pro-api.coingecko.com')
      assert.equal(req.headers.get('x-cg-pro-api-key'), config.COINGECKO_API_KEY)
      assert.equal(req.headers.has('x-sa-key'), false)
      return Response.json({ok:true})
    }
  }
  const mf = new Miniflare({workers:[options]})
  t.after(() => mf.dispose())
  const send = async (path, init, reason) => {
    const res = await mf.dispatchFetch('https://' + host + path, init)
    const body = await res.text()
    if(reason) assert.equal(JSON.parse(body).reason,reason)
    assert.ok(!body.includes(bindings.COINGECKO_API_KEY))
    return res.status
  }
  return {send, calls:()=>calls, restart: b => mf.setOptions({workers:[{...options,bindings:b ?? config}]})}
}

test('reject missing configuration, unsigned access and arbitrary routes', async t => {
  const {send} = await setup(t,{})
  assert.equal(await send('/health'),200)
  assert.equal(await send('/v1/global'),503)
  assert.equal(await send('/v1/global?url=other'),400)
  assert.equal(await send('/private'),404)
})

test('invitation, key possession, time, route binding, persistence and revocation', async t => {
  const {send,restart,calls} = await setup(t)
  const k = device(), path = '/v1/global'
  assert.equal(await send(path),401)
  assert.equal(await send(path,signed(k,path)),403)
  assert.equal(await send(enroll,signed(k,enroll,random())),401)
  assert.equal(await send(enroll,signed(k,enroll,bindings.JURY_CODE)),200)
  assert.equal(await send(path,signed(k,path,null,Date.now()-120000)),401)
  assert.equal(await send(path,signed(k,'/v1/markets')),401)
  const init = signed(k,path)
  assert.equal(await send(path,init),200)
  await restart()
  assert.equal(await send(path,init),409)
  assert.equal(await send(path,signed(k,path)),200)
  assert.equal(calls(),1)
  await restart({...bindings,JURY_CODE:random()})
  assert.equal(await send(path,signed(k,path)),403)
})

test('shared cache, independent evaluator limits and single owner', async t => {
  const {send,calls} = await setup(t)
  const a = device(), b = device(), path = '/v1/markets'
  for (const k of [a,b]) assert.equal(await send(enroll,signed(k,enroll,bindings.JURY_CODE)),200)
  const read = k => send(path,signed(k,path))
  assert.deepEqual(await Promise.all([read(a),read(b)]),[200,200])
  for (let i=0;i<18;i++) assert.equal(await read(a),200)
  assert.equal(await read(a),429)
  assert.equal(await read(b),200)
  assert.equal(calls(),1)
  assert.equal(await send(enroll,signed(device(),enroll,bindings.OWNER_CODE)),200)
  assert.equal(await send(enroll,signed(device(),enroll,bindings.OWNER_CODE)),429)
})

test('global minute budget survives restart across different evaluators', async t => {
  const {send,calls,restart} = await setup(t)
  for (let i=0;i<3;i++) {
    const k = device()
    assert.equal(await send(enroll,signed(k,enroll,bindings.JURY_CODE)),200)
    for (let j=0;j<10;j++) {
      const mint = '1'.repeat(31) + '23456789ABCDEFGHJKLMNPQRSTUVWXYZ'[10*i+j]
      const path = '/v1/solana/' + mint + '/quote'
      assert.equal(await send(path,signed(k,path)),i===2 ? 429 : 200)
    }
    if (i===1) await restart()
  }
  assert.equal(calls(),20)
})

test('jury campaign caps new devices and does not lock out the owner', async t => {
  const {send} = await setup(t)
  const first = device()
  for (let i=0;i<40;i++) {
    assert.equal(await send(enroll,signed(i ? device() : first,enroll,bindings.JURY_CODE)),200)
  }
  assert.equal(await send(enroll,signed(device(),enroll,bindings.JURY_CODE)),429)
  assert.equal(await send(enroll,signed(first,enroll,bindings.JURY_CODE)),200)
  assert.equal(await send(enroll,signed(device(),enroll,bindings.OWNER_CODE)),200)
})

test('v2 tester access is isolated from legacy grants, owner codes and cached data',async t=>{
  const {send,calls,restart}=await setup(t)
  const old=device(),fresh=device()
  const check=(key,path,code)=>send(path,signed(key,path,code))
  assert.equal(await check(old,enroll,bindings.OWNER_CODE),200)
  assert.equal(await check(old,'/v1/global'),200)
  assert.equal(await check(old,'/v2/global'),403)
  assert.equal(await check(old,'/v2/enroll',bindings.OWNER_CODE),403)
  assert.equal(await check(fresh,'/v2/enroll',bindings.JURY_CODE),200)
  assert.equal(await check(fresh,'/v1/global'),403)
  assert.equal(await check(fresh,'/v2/global'),200)
  assert.equal(calls(),1)
  assert.equal(await check(fresh,'/v2/order'),403)
  await restart()
  assert.equal(await check(fresh,'/v2/global'),200)
  await restart({...bindings,JURY_CODE:random()})
  assert.equal(await check(fresh,'/v2/global'),403)
})

test('isolated Preview separates wallet proof, tester enrollment and provider readiness',async t=>{
  const preview={ISOLATED_PREVIEW:'1'}
  const {send,calls,restart}=await setup(t,preview)
  const k=device()
  const check=(path,code)=>send(path,signed(k,path,code))
  assert.equal(await send('/health'),200)
  assert.equal(await send('/v2/status'),401)
  assert.equal(await check('/v2/status'),200)
  assert.equal(await check('/v1/global'),404)
  assert.equal(await check('/v2/enroll',bindings.JURY_CODE),503)
  await restart({...preview,JURY_CODE:bindings.JURY_CODE})
  assert.equal(await check('/v2/enroll',bindings.JURY_CODE),200)
  assert.equal(await check('/v2/global'),503)
  assert.equal(calls(),0)
})

test('Preview applies the additional upstream minute cap and still serves cached data',async t=>{
  const {send,calls}=await setup(t,{...bindings,ISOLATED_PREVIEW:'1'})
  const k=device()
  const check=(path,code)=>send(path,signed(k,path,code))
  assert.equal(await check('/v2/enroll',bindings.JURY_CODE),200)
  const other=device()
  assert.equal(await send('/v2/enroll',signed(other,'/v2/enroll',bindings.JURY_CODE)),200)
  for(let i=0;i<60;i++) {
    const path='/v2/contract/coin'+i
    assert.equal(await send(path,signed(i%2?k:other,path)),200)
  }
  assert.equal(await send('/v2/global',signed(k,'/v2/global'),'minute'),429)
  assert.equal(await check('/v2/contract/coin0'),200)
  assert.equal(calls(),60)
})

test('Preview tester has no wallet, shares quotes, and cannot exhaust another device with cache hits',async t=>{
  const {send,calls}=await setup(t,{...bindings,ISOLATED_PREVIEW:'1'})
  const a=device(), b=device()
  const path='/v2/quotes/SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3,So11111111111111111111111111111111111111112'
  for(const k of [a,b]) assert.equal(await send('/v2/enroll',signed(k,'/v2/enroll',bindings.JURY_CODE)),200)
  const read=k=>send(path,signed(k,path))
  assert.deepEqual(await Promise.all([read(a),read(b)]),[200,200])
  for(let i=0;i<58;i++) assert.equal(await read(a),200)
  assert.equal(await send(path,signed(a,path),'device_minute'),429)
  assert.equal(await read(b),200)
  assert.equal(calls(),1)
})
