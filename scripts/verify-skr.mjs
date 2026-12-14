import {resolveSkrDomain} from '@solana-mobile/skr-domain'
import {createSolanaRpc,address} from '@solana/kit'
import assert from 'node:assert/strict'
const rpc=createSolanaRpc('https://api.mainnet-beta.solana.com')
const mint=address('SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3')
const owner=address('YH3dnvKBzD2pPgNDoh8ew6Cw1VTZnwZm1hh8mbmx5tS')
const config={commitment:'finalized'}
const checks=await Promise.allSettled([
  (async()=>{
    const result=await resolveSkrDomain(rpc,'deceneus.skr',config)
    console.log('::notice::','deceneus.skr owner matches',result?.owner===owner)
    assert.equal(result?.owner,owner)
  })(),
  (async()=>{
    const {value}=await rpc.getAccountInfo(mint,{...config,encoding:'jsonParsed'}).send()
    console.log('::notice::','SKR',mint,value.owner,value.data.parsed.info.decimals)
    assert.equal(value.data.parsed.info.decimals,6)
    assert.equal(value.data.parsed.type,'mint')
    assert.equal(value.owner,'TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA')
    const accounts=await rpc.getTokenAccountsByOwner(owner,{mint},{...config,encoding:'jsonParsed'}).send()
    assert.ok(accounts.value.some(a=>a.pubkey==='F38AZXe6vpnDDkJVKWSw5tHke8JZ9uBVZBnuEjBS9qnc' &&
      a.account.data.parsed.info.owner===owner && a.account.data.parsed.info.mint===mint))
    console.log('::notice::','Recipient token accounts',accounts.value.map(a=>a.pubkey))
  })(),
  (async()=>{
    const dev=createSolanaRpc('https://api.devnet.solana.com')
    const test=address('4zMMC9srt5Ri5X14GAgXhaHii3GnPAEERYPJgZJDncDU')
    const {value}=await dev.getAccountInfo(test,{...config,encoding:'jsonParsed'}).send()
    console.log('::notice::','Devnet test USDC only',value.owner,value.data.parsed.info.decimals)
    assert.equal(value.data.parsed.info.decimals,6)
  })()
])
for(const result of checks) if(result.status==='rejected') {
  console.error('::error::',result.reason.message.slice(0,160))
  process.exitCode=1
}

// No private key and no sendTransaction. Simulate an unfunded ephemeral payer
// against the Devnet test mint. The network must reject before any transfer.
const {from58}=await import('../backend/checkin.mjs')
const testMint='4zMMC9srt5Ri5X14GAgXhaHii3GnPAEERYPJgZJDncDU'
const bytes=()=>crypto.getRandomValues(new Uint8Array(32))
const payer=bytes()
const message=Buffer.from([1,0,2,5,...payer,...bytes(),...bytes(),...from58(testMint),
  ...from58('TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA'),...bytes(),1,4,4,1,3,2,0,10,12,128,141,91,0,0,0,0,0,6])
const encoded=Buffer.concat([Buffer.of(1),Buffer.alloc(64),message]).toString('base64')
const sim=await fetch('https://api.devnet.solana.com',{method:'POST',headers:{'content-type':'application/json'},
  body:JSON.stringify({jsonrpc:'2.0',id:1,method:'simulateTransaction',
    params:[encoded,{encoding:'base64',replaceRecentBlockhash:true,sigVerify:false}]})})
const result=await sim.json()
console.log('::notice::Devnet test USDC, unfunded simulation only',JSON.stringify(result.result?.value?.err))
assert.ok(['AccountNotFound','InsufficientFundsForFee','InvalidAccountForFee'].includes(result.result?.value?.err))
