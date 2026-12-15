package com.seeker_advisor

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.*
import com.funkatronics.encoders.Base58
import com.seeker_advisor.core.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.json.JSONObject

internal const val RECIPIENT="YH3dnvKBzD2pPgNDoh8ew6Cw1VTZnwZm1hh8mbmx5tS"
internal const val SKR="SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3"
internal const val TOKEN_ACCOUNT="F38AZXe6vpnDDkJVKWSw5tHke8JZ9uBVZBnuEjBS9qnc"
internal const val SPL="TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA"

internal fun transfer(order:JSONObject, payer:String):ByteArray {
    require(order.getString("wallet")==payer)
    val keys=listOf(payer,order.getString("source"),TOKEN_ACCOUNT,SKR,SPL,order.getString("ref"))
    require(keys.distinct().size==6 && keys.all(::validMint))
    val hash=order.getString("blockhash")
    require(validMint(hash))
    val message=ByteBuffer.allocate(4+192+32+19).order(ByteOrder.LITTLE_ENDIAN)
    message.put(byteArrayOf(1,0,3,6))
    keys.forEach { message.put(Base58.decode(it)) }
    message.put(Base58.decode(hash))
    message.put(byteArrayOf(1,4,5,1,3,2,0,5,10,12)).putLong(6000000L).put(6)
    return byteArrayOf(1)+ByteArray(64)+message.array()
}

internal data class Pass(val data:JSONObject,val received:Long) {
    val jury=data.optBoolean("jury")
    val developer=data.optBoolean("developer")
    val wallet=data.optString("account")
    val until=data.optLong("until")
    val paidUntil=data.optLong("expires")
    val pending=data.optBoolean("pending")
    val enabled=BuildConfig.MAINNET_PAYMENTS && data.optBoolean("enabled")
    fun remaining(t:Long):Long {
        if(!data.optBoolean("authorized") || t<received) return 0
        return (until-data.getLong("now")-(t-received)).coerceAtLeast(0)
    }
}

internal class DailyAccess(private val context:Context) {
    var pass by mutableStateOf<Pass?>(null)
    var busy by mutableStateOf(false)
    var accessFailure by mutableStateOf<AccessError?>(null)
    var error by mutableStateOf(false)
    var order by mutableStateOf<JSONObject?>(null)
    var notice by mutableStateOf("")
    var tick by mutableLongStateOf(SystemClock.elapsedRealtime())
    val active get()=(pass?.remaining(tick)?:0)>0 && SecureGateway.access.value!=false
    private var revision=0
    fun reset() {
        revision++
        pass=null
        monitoringPass=null
        order=null
        notice=""
        context.getSharedPreferences("advisor",0).edit().remove("checkWallet").apply()
        SecureGateway.wallet=""
        SecureGateway.access.value=false
        SecureGateway.cache.clear()
        RadarMonitor.schedule(context,false)
    }
    suspend fun request(address:String, action:suspend ()->JSONObject) {
        if(busy) return
        val current=revision
        busy=true
        accessFailure=null
        error=false
        notice=""
        val start=SystemClock.elapsedRealtime()
        try {
            val result=action()
            if(current!=revision) return
            if(result.has("error")) { notice=result.getString("error"); return }
            if(result.has("order")) { order=result.getJSONObject("order"); return }
            val value=Pass(result,start)
            require(value.wallet.isEmpty() || value.wallet==address)
            tick=SystemClock.elapsedRealtime()
            pass=value
            monitoringPass=value
            SecureGateway.wallet=value.wallet
            SecureGateway.access.value=value.remaining(tick)>0
            context.getSharedPreferences("advisor",0).edit().putString("checkWallet",value.wallet).apply()
            RadarMonitor.schedule(context,active && RadarMonitor.enabled(context))
        } catch(e:kotlinx.coroutines.CancellationException) { throw e }
        catch(e:Exception) { if(current==revision) { accessFailure=e as? AccessError; error=true } }
        finally { busy=false }
    }
}

// Shared only in memory. elapsedRealtime includes sleep and is independent of wall time.
private var monitoringPass:Pass?=null
internal fun monitoringRemaining()=monitoringPass?.remaining(SystemClock.elapsedRealtime())

// A restarted job has no in-memory authorization. Revalidate before reading even cached data.
internal suspend fun monitoringAllowed(c:Context):Boolean {
    val start=SystemClock.elapsedRealtime()
    monitoringPass?.let {
        if(it.remaining(start)==0L || SecureGateway.access.value==false) {
            RadarMonitor.schedule(c,false)
            return false
        }
        if(start-it.received<300000) return true
    }
    val previous=monitoringPass
    val address=c.getSharedPreferences("advisor",0).getString("checkWallet","").orEmpty()
    return try {
        val status=SecureGateway.daily("status",address)
        if(previous!==monitoringPass) return false
        val checked=Pass(status,start)
        monitoringPass=checked
        if(checked.remaining(SystemClock.elapsedRealtime())==0L) {
            RadarMonitor.schedule(c,false)
            false
        } else {
            SecureGateway.wallet=status.optString("account")
            SecureGateway.access.value=true
            true
        }
    } catch(_:java.io.IOException) { false }
    catch(e:kotlinx.coroutines.CancellationException) { throw e }
    catch(_:Exception) { false }
}
