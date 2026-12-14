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
    const accounts=await rpc.getTokenAccountsByOwner(owner,{mint},{...config,encoding:'jsonParsed'}).send()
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
