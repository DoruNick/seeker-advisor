import {generateKeyPairSync,sign,randomBytes} from 'node:crypto'
import {to58} from '../backend/checkin.mjs'
const host=process.argv[2]
if(!/^[a-z0-9-]+-seeker-advisor\.potoroacadorunicolae\.workers\.dev$/.test(host)) throw Error('Preview only')
const device=generateKeyPairSync('ec',{namedCurve:'prime256v1'})
const key=device.publicKey.export({format:'der',type:'spki'}).toString('base64')
const actor=generateKeyPairSync('ed25519')
const address=to58(actor.publicKey.export({format:'der',type:'spki'}).subarray(-32))
async function check(path,status,wallet='',proof='',method='GET'){
 const headers={}
 if(wallet){
  const time=Date.now().toString(),nonce=randomBytes(16).toString('hex')
  const msg=['SA1',host,method,path,time,nonce,key,wallet,proof].join('\n')
  const signature=sign('sha256',Buffer.from(msg),{key:device.privateKey,dsaEncoding:'ieee-p1363'}).toString('base64')
  for(const [name,value] of Object.entries({key,time,nonce,wallet,signature,'wallet-proof':proof})) headers['x-sa-'+name]=value
 }
 const res=await fetch('https://'+host+path,{headers,method,redirect:'manual',signal:AbortSignal.timeout(12000)})
 console.log('::notice::'+path+' '+(wallet?'signed':'unsigned')+' HTTP '+res.status)
 if(!status.includes(res.status)) throw Error(path+' unexpected HTTP '+res.status)
 return res.json()
}
const health=await check('/health',[200])
if(health.environment!=='preview') throw Error('not isolated')
await check('/v1/global',[404])
await check('/v2/status',[401])
await check('/v2/enroll',[401],'','','POST')
await check('/v2/global',[401])
const challenge=await check('/v2/challenge',[200],address)
const proof=to58(sign(null,Buffer.from(challenge.message),actor.privateKey))
const result=await check('/v2/prove',[200],address,proof)
if(result.account!==address || result.authorized || result.enabled) throw Error('wallet policy')
await check('/v2/status',[200],address)
await check('/v2/order',[403],address)
await check('/v2/logout',[200],address)
// The batch route was added in build 11. No invitation or market credits needed.
await check('/v2/quotes/SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3',[401])
