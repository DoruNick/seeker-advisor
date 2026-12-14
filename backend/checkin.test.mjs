import {test} from 'node:test'
import assert from 'node:assert/strict'
import {randomBytes,generateKeyPairSync,sign} from 'node:crypto'
import {DatabaseSync} from 'node:sqlite'
import {MAINNET_PAYMENTS,MINT,OWNER,DEST,PROGRAM,to58,prepare,verify,record,reconcile,access,init,paymentMessage} from './checkin.mjs'

const random=()=>to58(randomBytes(32))
const {publicKey,privateKey}=generateKeyPairSync('ed25519')
const wallet=to58(publicKey.export({format:'der',type:'spki'}).subarray(-32))
const genesis='5eykt4UsFv8P8NJdTREpY1vzqKqZKvdp'
const now=Date.now(), day=86400000
const order={wallet,source:random(),ref:random(),blockhash:random(),created:now,lastValidBlockHeight:123}
const message=paymentMessage(order)
const raw=sign(null,message,privateKey)
const signature=to58(raw)
const balance=(accountIndex,owner,amount)=>({accountIndex,owner,programId:PROGRAM,mint:MINT,uiTokenAmount:{amount:String(amount),decimals:6}})
const before=[balance(1,wallet,7000000),balance(2,OWNER,1)]
const after=[balance(1,wallet,1000000),balance(2,OWNER,6000001)]
const tx={transaction:[Buffer.concat([Buffer.of(1),raw,message]).toString('base64'),'base64'],
  blockTime:Math.floor(now/1000),meta:{err:null,preTokenBalances:before,postTokenBalances:after}}
function database() {
  const db=new DatabaseSync(':memory:')
  const run=(q,...args)=>{
    if(q.startsWith('CREATE')) return db.exec(q)
    const result=db.prepare(q).all(...args)
    return {toArray:()=>result}
  }
  const store={transactionSync(fn){
    db.exec('BEGIN')
    try {const value=fn(); db.exec('COMMIT'); return value}
    catch(e){db.exec('ROLLBACK');throw e}
  }}
  init(run)
  run('INSERT INTO orders VALUES(?,?,?)',wallet,order.ref,JSON.stringify(order))
  return {run,store}
}
test('synthetic signed TransferChecked, 6 SKR and release lock',async()=>{
  assert.equal(MAINNET_PAYMENTS,false)
  assert.equal(message.length,247)
  assert.equal(Buffer.from(message).readBigUInt64LE(238),6000000n)
  assert.ok(await verify(order,signature,tx,genesis,now))
})
for(const [label,change] of Object.entries({
  failed:t=>{t.meta.err={custom:1}},
  mint:t=>{t.meta.postTokenBalances[1].mint=random()},
  recipient:t=>{t.meta.postTokenBalances[1].owner=random()},
  sender:t=>{t.meta.preTokenBalances[0].owner=random()},
  amount:t=>{t.meta.postTokenBalances[1].uiTokenAmount.amount='6000000'},
  decimals:t=>{t.meta.postTokenBalances[0].uiTokenAmount.decimals=9},
  program:t=>{t.meta.postTokenBalances[0].programId=random()},
  signature:t=>{t.transaction[0]='AA=='}
})) test('reject '+label,async()=>{
  const edited=structuredClone(tx)
  change(edited)
  assert.equal(await verify(order,signature,edited,genesis,now),false)
})
test('wrong reference or network rejected',async()=>{
  assert.equal(await verify({...order,ref:random()},signature,tx,genesis,now),false)
  assert.equal(await verify(order,signature,tx,'devnet',now),false)
})
test('interruption, finalized recovery and atomic duplicate handling',async()=>{
  const {store,run}=database()
  await assert.rejects(reconcile(store,run,order,async()=>{throw Error('offline')}))
  const call=async method=>({getGenesisHash:genesis,getSignaturesForAddress:[{signature,err:null}],getTransaction:tx})[method]
  const results=await Promise.all([reconcile(store,run,order,call),reconcile(store,run,order,call)])
  assert.equal(results.filter(Boolean).length,1)
  const rows=run('SELECT * FROM receipts').toArray()
  assert.equal(rows.length,1)
  assert.equal(rows[0].expires-rows[0].paid,day)
  assert.equal(run('SELECT * FROM orders').toArray().length,0)
})
test('active period, expiry, fresh order and replay rollback',()=>{
  const {store,run}=database()
  assert.ok(record(store,run,order,signature,now))
  const next={...order,ref:random()}
  run('INSERT INTO orders VALUES(?,?,?)',wallet,next.ref,JSON.stringify(next))
  assert.equal(record(store,run,next,'another',now+day-1),false)
  assert.throws(()=>record(store,run,next,signature,now+day))
  assert.ok(record(store,run,next,'another',now+day))
})
test('wallet-bound challenge, reinstall on another device, wallet switch, expiry and free developer policy',async()=>{
  const {store,run}=database()
  record(store,run,order,signature,now)
  for(const id of ['device','reinstalled']) {
    const exec=(op,extra={},time=now)=>access(store,run,{id,wallet,path:'/v2/'+op,...extra},null,time)
    const {data}=await exec('challenge')
    const sig=to58(sign(null,Buffer.from(data.message),privateKey))
    assert.equal((await exec('prove',{signature:sig})).data.authorized,true)
    assert.equal((await exec('prove',{signature:sig})).status,401)
    assert.equal((await exec('markets')).market,true)
    assert.equal((await exec('markets',{wallet:OWNER})).status,403)
    assert.equal((await exec('markets',{},now+day)).status,403)
    assert.equal((await exec('order')).status,403)
    await exec('logout')
    assert.equal((await exec('markets')).status,403)
  }
  // Fixture substitutes an already authenticated session, never the developer key.
  run('INSERT INTO sessions VALUES(?,?,?)','dev',OWNER,now+day)
  const dev=await access(store,run,{id:'dev',wallet:OWNER,path:'/v2/status'},null,now)
  assert.ok(dev.data.developer && dev.data.authorized)
})
test('insufficient token or fee balance and exact recipient',async()=>{
  const token=(owner,amount)=>({owner:PROGRAM,data:{parsed:{info:{owner,mint:MINT,state:'initialized',tokenAmount:{decimals:6,amount}}}}})
  const call=(units,sol)=>async(method,params)=>{
    if(method==='getAccountInfo') assert.equal(params[0],DEST)
    return {getGenesisHash:genesis,getTokenAccountsByOwner:{value:[{pubkey:order.source,account:token(wallet,units)}]},
      getAccountInfo:{value:token(OWNER,'1')},getLatestBlockhash:{value:{blockhash:order.blockhash}},
      getBalance:{value:sol},getFeeForMessage:{value:5000}}[method]
  }
  assert.equal((await prepare(wallet,call('5999999',9000))).error,'SKR')
  assert.equal((await prepare(wallet,call('6000000',4999))).error,'SOL')
  assert.equal((await prepare(wallet,call('6000000',5000))).fee,5000)
})
test('a finalized failed payment permits a fresh order only after blockhash expiry', async()=>{
  const {store,run}=database()
  let height=123
  const rpc=async method=>({getGenesisHash:genesis,getBlockHeight:height,
    getSignaturesForAddress:[{signature,err:{InstructionError:[0,'InvalidArgument']}}]})[method]
  await reconcile(store,run,order,rpc)
  assert.equal(run('SELECT * FROM orders').toArray().length,1)
  height=200
  await reconcile(store,run,order,rpc)
  assert.equal(run('SELECT * FROM orders').toArray().length,0)
  assert.equal(run('SELECT * FROM receipts').toArray().length,0)
})
