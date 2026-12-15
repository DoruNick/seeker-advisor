package com.seeker_advisor

import android.app.*
import android.app.job.*
import android.content.*
import android.os.SystemClock
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationCompat
import com.seeker_advisor.core.*
import com.seeker_advisor.feature.radar.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.math.BigDecimal

internal fun ruleName(index: Int, ro: Boolean): String {
    val labels = if (ro) listOf("Preț","Volum","Lichiditate") else listOf("Price","Volume","Liquidity")
    return labels[index/2] + if(index%2==0) " ≥" else " ≤"
}

internal fun nextHit(previous: String, rule: Rule): String = when(rule.state) {
    AlertState.UNKNOWN -> previous
    AlertState.TRIGGERED -> rule.limit!!.stripTrailingZeros().toPlainString()
    else -> ""
}

internal fun radarIntent(context: Context) = PendingIntent.getActivity(context, 15,
    Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

// Service lifetime only. elapsedRealtime includes sleep and ignores wall-clock edits.
internal class FastTiming(private val clock:()->Long) {
    private var startDue=0L
    private val saved=mutableStateMapOf<String,Long>()
    fun start(seconds:Long) { startDue=clock()+seconds*1000 }
    fun defer(key:String,seconds:Long) { saved[key]=clock()+seconds*1000 }
    fun forget(key:String) { saved.remove(key) }
    fun clear() { startDue=0; saved.clear() }
    fun waiting(key:String) = clock()<maxOf(startDue,saved[key] ?: 0L)
    fun newlyDue(key:String) = saved.containsKey(key) && !waiting(key)
    fun delayMillis(seconds:Long):Long {
        val now=clock()
        val regular=if(startDue>now) startDue-now else seconds*1000
        return saved.values.filter { it>now }.minOfOrNull { it-now }?.coerceAtMost(regular) ?: regular
    }
}

internal object RadarMonitor {
    private const val JOB = 1506
    private val lock = Mutex()
    val fast = mutableStateOf(false)
    val timing=FastTiming(SystemClock::elapsedRealtime)
    fun changed(key:String,seconds:Long,active:Boolean) {
        if(fast.value && active) timing.defer(key,seconds) else timing.forget(key)
    }
    private fun prefs(c: Context) = c.getSharedPreferences("advisor",Context.MODE_PRIVATE)

    fun scheduled(c: Context) = c.getSystemService(JobScheduler::class.java).getPendingJob(JOB)!=null

    fun schedule(c: Context, enabled: Boolean) {
        val scheduler = c.getSystemService(JobScheduler::class.java)
        if (!enabled) {
            scheduler.cancel(JOB)
            c.stopService(Intent(c,RadarService::class.java))
        } else if (scheduler.getPendingJob(JOB)==null) {
            scheduler.schedule(JobInfo.Builder(JOB,ComponentName(c,RadarJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true).setPeriodic(15*60_000L).build())
        }
    }

    fun enabled(c: Context) = prefs(c).getString("background","")=="1" &&
        prefs(c).getString("notify","")=="1" && c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    // All callers run on Main. Persist the transition before issuing one notification per mint.
    fun evaluate(c: Context, mint: String, quote: Quote, manual:Boolean=false): Boolean {
        val p = prefs(c)
        val s = Session(c)
        val keys = List(6) { "alert:$mint:$it" }
        val rules = smartRules(quote,keys.map { k ->
            s.get(k).toBigDecimalOrNull()?.takeIf { it.signum()>0 && s.get("$k:off")!="1" }
        })
        fun pending(i:Int)=!manual && fast.value && timing.waiting(keys[i])
        if(keys.indices.none { rules[it].limit!=null && !pending(it) }) return false
        val stamp = "observed:$mint"
        if (quote.observedAt.toEpochMilli() < p.getLong(stamp,0)) return false
        val edit = p.edit().putLong(stamp,quote.observedAt.toEpochMilli())
        val lines = mutableListOf<String>()
        val detected=java.time.Instant.now()
        edit.putString("lastCheck:$mint",detected.localTime())
        val fx = if (s.eur) p.getString("fxRate",null)?.toBigDecimalOrNull() else null
        fun amount(v: BigDecimal?) = if(fx!=null) v?.times(fx).show(" EUR") else v.show()
        rules.forEachIndexed { i,r ->
            if(pending(i)) return@forEachIndexed
            timing.forget(keys[i])
            val key = keys[i]+":hit"
            val old = s.get(key)
            val next = nextHit(old,r)
            if(next!=old) {
                edit.putString(key,next)
                if(next.isNotEmpty()) lines.add(ruleName(i,s.ro)+" "+amount(r.limit)+" · "+amount(r.actual))
            }
        }
        edit.apply()
        if(lines.isNotEmpty() && s.get("notify")=="1") notifyRadar(c,mint,lines.joinToString("\n")+"\n"+
            s.tr("Detected · ","Detectată · ")+detected.localTime())
        return lines.isNotEmpty()
    }

    suspend fun check(c: Context) = lock.withLock {
        val p = prefs(c)
        val now = System.currentTimeMillis()
        if (!enabled(c) || p.getLong("pause",0)>now || !monitoringAllowed(c)) return@withLock
        val all = p.all
        val mints = all.keys.filter { it.startsWith("alert:") && it.count { ch -> ch==':' }==2 &&
            all["$it:off"]!="1" && (all[it] as? String)?.toBigDecimalOrNull()?.signum()==1 }
            .map { it.split(':')[1] }.distinct().filter(::assetKey).sortedBy { p.getLong("checked:$it",0) }
        val interval = Session(c).seconds*1000
        // Reserve headroom for interactive requests and rotate across large sets.
        val due=mints.filter { mint ->
            val keys=(0..5).map { "alert:$mint:$it" }.filter {
                all["$it:off"]!="1" && (all[it] as? String)?.toBigDecimalOrNull()?.signum()==1
            }
            val elapsed=now-p.getLong("checked:$mint",0)
            (!fast.value || keys.any { !timing.waiting(it) }) &&
                (elapsed<0 || elapsed>=interval || (fast.value && keys.any(timing::newlyDue)))
        }.take(4)
        val spl=due.filterNot { it==NATIVE_SOL }
        val grouped=if(spl.size>1) try { SecureGateway.quotes(spl) }
            catch(e:CancellationException) { throw e }
            catch(e:AccessError) {
                if(e.status==429) p.edit().putLong("pause",now+e.retrySeconds*1000).apply()
                emptyMap()
            } catch(_:Exception) { emptyMap() } else null
        for(mint in due) {
            if(!enabled(c)) break
            p.edit().putLong("checked:$mint",now).apply()
            try {
                val quote = if(grouped!=null && mint!=NATIVE_SOL) grouped[mint] ?: continue else SecureGateway.quoteBySolanaMint(mint)
                currentCoroutineContext().ensureActive()
                if(enabled(c)) evaluate(c,mint,quote)
            } catch(e: CancellationException) { throw e }
            catch(e: AccessError) {
                if(e.status in listOf(401,403,429)) {
                    p.edit().putLong("pause",now+(if(e.status==429) e.retrySeconds*1000 else 15*60_000L)).apply()
                    break
                }
            } catch(_: Exception) { break }
        }
    }
}

class RadarService : Service() {
    private val scope = CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var monitoring: Job? = null
    override fun onBind(intent: Intent?) = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if(!RadarMonitor.enabled(this)) { stopSelf(); return START_NOT_STICKY }
        val manager = getSystemService(NotificationManager::class.java)
        val s = Session(this)
        manager.createNotificationChannel(NotificationChannel("monitor","Crypto Radar · Live",NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this,1,Intent(this,RadarService::class.java).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)
        if(intent?.action=="stop") { stopSelf(); return START_NOT_STICKY }
        val notification = NotificationCompat.Builder(this,"monitor").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true).setContentTitle("Crypto Radar").setContentIntent(radarIntent(this))
            .setContentText(s.tr("Fast monitoring · timing may vary","Monitorizare rapidă · interval variabil"))
            .addAction(0,s.tr("Stop fast mode","Oprește modul rapid"),stop).build()
        try { startForeground(1506,notification) }
        catch(_: RuntimeException) { stopSelf(); return START_NOT_STICKY }
        if(monitoring==null) RadarMonitor.timing.start(s.seconds)
        RadarMonitor.fast.value = true
        if(monitoring==null) monitoring=scope.launch {
            while(RadarMonitor.enabled(this@RadarService)) {
                val remaining=monitoringRemaining()
                if(remaining==0L) break
                delay(minOf(RadarMonitor.timing.delayMillis(s.seconds),remaining ?: Long.MAX_VALUE))
                if(monitoringRemaining()==0L) break
                RadarMonitor.check(this@RadarService)
            }
            stopSelf()
        }
        return START_NOT_STICKY
    }
    override fun onTimeout(startId: Int, fgsType: Int) { stopSelf() }
    override fun onDestroy() {
        scope.cancel()
        RadarMonitor.timing.clear()
        RadarMonitor.fast.value=false
        super.onDestroy()
    }
}

class RadarJob : JobService() {
    private var task: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        if (RadarMonitor.fast.value || !RadarMonitor.enabled(this)) return false
        task = CoroutineScope(Dispatchers.Main).launch {
            RadarMonitor.check(this@RadarJob)
            jobFinished(params,false)
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean {
        task?.cancel()
        // Ask Android to reschedule an interrupted check only if the user still opts in.
        return RadarMonitor.enabled(this) && !RadarMonitor.fast.value && RadarMonitor.scheduled(this)
    }
}
