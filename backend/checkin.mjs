// Fixed Mainnet policy. Enabling requires a separate reviewed release on both sides.
export const MAINNET_PAYMENTS = false
export const OWNER = 'YH3dnvKBzD2pPgNDoh8ew6Cw1VTZnwZm1hh8mbmx5tS'
export const MINT = 'SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3'
export const DEST = 'F38AZXe6vpnDDkJVKWSw5tHke8JZ9uBVZBnuEjBS9qnc'
export const PROGRAM = 'TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA'
const GENESIS = '5eykt4UsFv8P8NJdTREpY1vzqKqZKvdp'
const units = 6000000n
const day = 86400000
const alphabet = '123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz'
export function from58(s, size=32) {
  if(typeof s!=='string' || s.length>90) throw Error('encoding')
  let n=0n
  for(const char of s) {
    const digit=alphabet.indexOf(char)
    if(digit<0) throw Error('encoding')
    n=n*58n+BigInt(digit)
  }
  const bytes=[]
  while(n) { bytes.unshift(Number(n%256n)); n/=256n }
  for(const c of s) { if(c!=='1') break; bytes.unshift(0) }
  if(bytes.length!==size) throw Error('length')
  return Uint8Array.from(bytes)
}
export function to58(bytes) {
  let n=0n, out=''
  for(const b of bytes) n=n*256n+BigInt(b)
  while(n) { out=alphabet[Number(n%58n)]+out; n/=58n }
  for(const b of bytes) { if(b) break; out='1'+out }
  return out
}
export async function proof(wallet, message, signature) {
  try {
    const key=await crypto.subtle.importKey('raw',from58(wallet),'Ed25519',false,['verify'])
    return await crypto.subtle.verify('Ed25519',key,from58(signature,64),message)
  } catch { return false }
}
const b64 = a=>btoa(String.fromCharCode(...a))
export function paymentMessage({wallet,source,ref,blockhash}) {
  // Legacy message, one signer, two writable token accounts. The reference
  // is a read-only non-signer on TransferChecked (Solana Pay convention).
  const keys=[wallet,source,DEST,MINT,PROGRAM,ref]
  if(new Set(keys).size!==6) throw Error('accounts')
  const amount=new Uint8Array(8)
  new DataView(amount.buffer).setBigUint64(0,units,true)
  return Uint8Array.from([1,0,3,6,...keys.flatMap(k=>Array.from(from58(k))),
    ...from58(blockhash),1,4,5,1,3,2,0,5,10,12,...amount,6])
}
export async function rpc(method,params=[]) {
  const res=await fetch('https://api.mainnet-beta.solana.com',{
    method:'POST',redirect:'error',headers:{'content-type':'application/json'},
    body:JSON.stringify({jsonrpc:'2.0',id:1,method,params}),signal:AbortSignal.timeout(8000)})
  if(!res.ok) throw Error('rpc')
  const json=await res.json()
  if(json.error || !('result' in json)) throw Error('rpc')
  return json.result
}
const finalized={commitment:'finalized'}
export async function prepare(wallet, call=rpc) {
  if(await call('getGenesisHash')!==GENESIS) throw Error('network')
  const parsed={...finalized,encoding:'jsonParsed'}
  const [accounts,dest,hash,lamports]=await Promise.all([
    call('getTokenAccountsByOwner',[wallet,{mint:MINT},parsed]),
    call('getAccountInfo',[DEST,parsed]),call('getLatestBlockhash',[finalized]),call('getBalance',[wallet,finalized])])
  const token=(a,owner)=>{
    const info=a?.data?.parsed?.info
    return a?.owner===PROGRAM && info?.mint===MINT && info.owner===owner &&
      info.state==='initialized' && info.tokenAmount.decimals===6
  }
  if(!token(dest.value,OWNER)) throw Error('recipient')
  const source=accounts.value.find(({account})=>token(account,wallet) &&
    BigInt(account.data.parsed.info.tokenAmount.amount)>=units)?.pubkey
  if(!source) return {error:'SKR'}
  const order={wallet,source,ref:to58(crypto.getRandomValues(new Uint8Array(32))),...hash.value}
  const fee=(await call('getFeeForMessage',[b64(paymentMessage(order)),finalized])).value
  if(!Number.isSafeInteger(fee) || fee<=0) throw Error('fee')
  return lamports.value<fee ? {error:'SOL'} : {...order,fee}
}
export async function verify(order,signature,tx,genesis,now) {
  try {
    const msg=paymentMessage(order)
    if(genesis!==GENESIS || tx.meta.err!==null || !Number.isSafeInteger(tx.blockTime) ||
       tx.blockTime*1000<order.created-60000 || tx.blockTime*1000>now+60000 ||
       tx.transaction[1]!=='base64' || tx.transaction[0]!==b64([1,...from58(signature,64),...msg]) ||
       !await proof(order.wallet,msg,signature)) return false
    const balance=(rows,index,owner)=>{
      const row=rows.find(r=>r.accountIndex===index)
      if(row.programId!==PROGRAM || row.mint!==MINT || row.owner!==owner || row.uiTokenAmount.decimals!==6)
        throw Error('account')
      return BigInt(row.uiTokenAmount.amount)
    }
    const delta=(i,owner)=>balance(tx.meta.postTokenBalances,i,owner)-balance(tx.meta.preTokenBalances,i,owner)
    return delta(1,order.wallet)===-units && delta(2,OWNER)===units
  } catch { return false }
}
export function init(run) {
  run(`CREATE TABLE IF NOT EXISTS challenges(id TEXT PRIMARY KEY, message TEXT, wallet TEXT, deadline INTEGER);
    CREATE TABLE IF NOT EXISTS sessions(id TEXT PRIMARY KEY, wallet TEXT, deadline INTEGER);
    CREATE TABLE IF NOT EXISTS orders(wallet TEXT PRIMARY KEY, ref TEXT UNIQUE, payload TEXT);
    CREATE TABLE IF NOT EXISTS receipts(signature TEXT PRIMARY KEY, ref TEXT UNIQUE, wallet TEXT, paid INTEGER, expires INTEGER);
    CREATE INDEX IF NOT EXISTS wallet_paid ON receipts(wallet,paid)`)
}
export function record(store,run,order,signature,now) {
  return store.transactionSync(()=>{
    const current=run('SELECT ref FROM orders WHERE wallet=?',order.wallet).toArray()[0]
    if(current?.ref!==order.ref || run('SELECT 1 FROM receipts WHERE wallet=? AND expires>?',order.wallet,now).toArray().length) return false
    run('INSERT INTO receipts VALUES(?,?,?,?,?)',signature,order.ref,order.wallet,now,now+day)
    run('UPDATE sessions SET deadline=? WHERE wallet=? AND deadline>?',now+day,order.wallet,now)
    run('DELETE FROM orders WHERE ref=?',order.ref)
    return true
  })
}
export async function reconcile(store,run,order,call=rpc) {
  const genesis=await call('getGenesisHash')
  if(genesis!==GENESIS) throw Error('network')
  const rows=await call('getSignaturesForAddress',[order.ref,{...finalized,limit:8}])
  for(const {signature,err} of rows) {
    if(err!==null) continue
    const tx=await call('getTransaction',[signature,{...finalized,encoding:'base64',maxSupportedTransactionVersion:0}])
    if(!tx) throw Error('pending')
    if(await verify(order,signature,tx,genesis,Date.now())) {
      return record(store,run,order,signature,Date.now())
    }
  }
  // Never replace a live payment or one with an unresolved chain result.
  if(rows.length<8 && rows.every(r=>r.err!=null) && await call('getBlockHeight',[finalized])>order.lastValidBlockHeight+64) {
    const again=await call('getSignaturesForAddress',[order.ref,{...finalized,limit:8}])
    if(again.length<8 && again.every(r=>r.err!=null)) run('DELETE FROM orders WHERE ref=?',order.ref)
  }
  return false
}

export const operations=['status','challenge','prove','logout','order','recover','enroll']
export async function access(store,run,auth,epoch,now) {
  const {id,path,wallet,signature,role}=auth
  const op=path.slice(4)
  const first=(...args)=>run(...args).toArray()[0]
  const deny=status=>({status})
  if(role && role!=='JURY_CODE') return deny(403)
  if(op==='enroll') {
    const start=first('SELECT started FROM campaign WHERE epoch=?',epoch)?.started ?? now
    if(!epoch || now>=start+30*day) return deny(403)
    if(!first('SELECT 1 FROM devices WHERE id=? AND epoch=?',id,epoch) &&
       first('SELECT count(*) n FROM devices WHERE epoch=?',epoch).n>=40) return deny(429)
    run('INSERT OR IGNORE INTO campaign VALUES(?,?)',epoch,now)
    run('INSERT OR REPLACE INTO devices VALUES(?,?)',id,epoch)
  }
  if(op==='logout' || op==='challenge') {
    run('DELETE FROM sessions WHERE id=?',id)
    run('DELETE FROM challenges WHERE id=?',id)
    if(op==='logout') return {status:200,data:{loggedOut:true}}
    try { from58(wallet) } catch { return deny(400) }
    const message=['Seeker Advisor | Daily Check-in','Wallet ownership only. No transaction.',
      wallet,id,crypto.randomUUID(),new Date(now+120000).toISOString()].join('\n')
    run('DELETE FROM challenges WHERE deadline<=?',now)
    run('INSERT INTO challenges VALUES(?,?,?,?)',id,message,wallet,now+120000)
    return {status:200,data:{message}}
  }
  if(op==='prove') {
    const challenge=first('SELECT * FROM challenges WHERE id=?',id)
    if(!challenge || challenge.wallet!==wallet || challenge.deadline<=now ||
      !await proof(wallet,new TextEncoder().encode(challenge.message),signature)) return deny(401)
    const valid=run('DELETE FROM challenges WHERE id=? AND message=? AND deadline>? RETURNING id',
      id,challenge.message,Date.now()).toArray()
    if(!valid.length) return deny(401)
    run('DELETE FROM sessions WHERE deadline<=?',now)
    run('INSERT OR REPLACE INTO sessions VALUES(?,?,?)',id,wallet,now+day)
  }
  const session=first('SELECT * FROM sessions WHERE id=? AND deadline>?',id,now)
  const account=session?.wallet===wallet ? wallet : ''
  const tester=epoch && first('SELECT 1 FROM devices WHERE id=? AND epoch=?',id,epoch)
  const end=tester ? first('SELECT started FROM campaign WHERE epoch=?',epoch).started+30*day : 0
  const jury=end>now
  const developer=account===OWNER
  const history=()=>account ? run('SELECT signature,paid,expires FROM receipts WHERE wallet=? ORDER BY paid DESC',account).toArray() : []
  const pending=()=>first('SELECT payload FROM orders WHERE wallet=?',account)?.payload
  if(op==='recover' || op==='order') {
    if(!account || jury || developer || !MAINNET_PAYMENTS) return deny(403)
    const prior=pending()
    if(prior) await reconcile(store,run,JSON.parse(prior))
    if(op==='order' && !prior) {
      if(history()[0]?.expires>now) return deny(409)
      const order=await prepare(account)
      if(order.error) return {status:200,data:order}
      order.created=Date.now()
      if(!first('SELECT 1 FROM sessions WHERE id=? AND wallet=? AND deadline>?',id,account,order.created) ||
        pending() || history()[0]?.expires>order.created) return deny(409)
      run('INSERT INTO orders VALUES(?,?,?)',account,order.ref,JSON.stringify(order))
      return {status:200,data:{order}}
    }
  }
  if(op==='recover' || op==='order') {
    now=Date.now()
    const bound=first('SELECT * FROM sessions WHERE id=? AND wallet=? AND deadline>?',id,account,now)
    if(!bound) return deny(401)
    session.deadline=bound.deadline
  }
  const last=account ? first('SELECT expires FROM receipts WHERE wallet=? ORDER BY paid DESC LIMIT 1',account)?.expires : 0
  const until=jury ? end : developer ? session.deadline : Math.min(last||0,session?.deadline||0)
  if(!operations.includes(op)) return until>Date.now() ? {market:true,jury} : deny(403)
  return {status:200,data:{authorized:until>now,now,until,expires:last||0,history:history(),account,
    pending:!!account && !!pending(),jury,developer,enabled:MAINNET_PAYMENTS}}
}
