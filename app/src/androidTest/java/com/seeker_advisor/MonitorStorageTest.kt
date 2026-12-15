package com.seeker_advisor

import android.app.job.JobScheduler
import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class MonitorStorageTest {
    private val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
        override fun getSharedPreferences(name: String?, mode: Int) =
            baseContext.getSharedPreferences("isolated_advisor_test", Context.MODE_PRIVATE)
    }

    @Test fun nativeAndWrappedSurviveNavigationAndRestart() {
        val prefs=context.getSharedPreferences("advisor",0)
        try {
            val s=Session(context)
            s.put("favorites","$NATIVE_SOL,$WSOL,$NATIVE_SOL")
            val restored=Session(context)
            assertEquals(listOf(NATIVE_SOL,WSOL),restored.list("favorites"))
            for(i in 1..3) {
                restored.go(i,NATIVE_SOL)
                assertEquals(NATIVE_SOL,restored.selections[i])
                restored.go(i,WSOL)
                assertEquals(WSOL,restored.selections[i])
            }
        } finally { prefs.edit().clear().commit() }
    }

    @Test fun reloadV14PreferencesAndCosts() {
        val prefs=context.getSharedPreferences("advisor",0)
        prefs.edit().clear().commit()
        try {
            val s=Session(context)
            val h=Holding("manual",WSOL,1000.toBigDecimal(),3000.toBigDecimal())
            s.save(listOf(h))
            s.put("favorites",WSOL)
            s.put("alert:$WSOL:0","0.5")
            s.put("currency","EUR")
            val restored=Session(context)
            restored.rate="0.92".toBigDecimal()
            assertEquals(listOf(h),restored.visible())
            assertEquals(listOf(WSOL),restored.list("favorites"))
            assertEquals("0.5",restored.get("alert:$WSOL:0"))
            assertEquals("0.46".toBigDecimal().show(" EUR"),restored.money("0.5".toBigDecimal()))
        } finally { prefs.edit().clear().commit() }
    }

    @Test fun schedulePersistentConnectedJobOnlyOnce() {
        val scheduler=context.getSystemService(JobScheduler::class.java)
        val before=scheduler.allPendingJobs.filter { it.service.className==RadarJob::class.java.name }
        try {
            repeat(2) { RadarMonitor.schedule(context,true) }
            val job=scheduler.allPendingJobs.single { it.service.className==RadarJob::class.java.name }
            assertTrue(job.isPeriodic)
            assertTrue(job.isPersisted)
            assertEquals(900000L,job.intervalMillis)
        } finally {
            if(before.isEmpty()) RadarMonitor.schedule(context,false)
        }
    }

    @Test fun fastSaveDoesNotLatchImmediatelyAndStandardNeedsNoFastService() {
        val prefs=context.getSharedPreferences("advisor",0)
        val key="alert:$WSOL:0"
        val quote=com.seeker_advisor.core.Quote(55.toBigDecimal(),java.time.Instant.now(),null,null,null)
        prefs.edit().clear().putString(key,"50").commit()
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                RadarMonitor.fast.value=true
                RadarMonitor.changed(key,60,true)
                assertFalse(RadarMonitor.evaluate(context,WSOL,quote))
                assertFalse(prefs.contains("$key:hit"))
                RadarMonitor.fast.value=false
                RadarMonitor.timing.clear()
                assertTrue(RadarMonitor.evaluate(context,WSOL,quote))
                assertFalse(RadarMonitor.evaluate(context,WSOL,quote))
            }
        } finally {
            RadarMonitor.fast.value=false
            RadarMonitor.timing.clear()
            prefs.edit().clear().commit()
        }
    }

    @Test fun notificationOnlyOnCrossing() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        val prefs = context.getSharedPreferences("advisor",0)
        val permission = android.Manifest.permission.POST_NOTIFICATIONS
        val grant = android.os.Build.VERSION.SDK_INT>=33 &&
            context.checkSelfPermission(permission)!=android.content.pm.PackageManager.PERMISSION_GRANTED
        if(grant) instrumentation.uiAutomation.grantRuntimePermission(context.packageName,permission)
        fun evaluate(amount: Int) = instrumentation.runOnMainSync {
            RadarMonitor.evaluate(context,WSOL,com.seeker_advisor.core.Quote(
                amount.toBigDecimal(),java.time.Instant.now(),null,null,null))
        }
        fun active() = manager.activeNotifications.any { it.tag==WSOL && it.id==15 }
        fun awaitState(expected: Boolean) {
            for(i in 0..49) {
                if(active()==expected) return
                Thread.sleep(100)
            }
            assertEquals(expected,active())
        }
        try {
            prefs.edit().clear().putString("notify","1").putString("alert:$WSOL:0","50").commit()
            evaluate(55)
            awaitState(true)
            manager.cancel(WSOL,15)
            awaitState(false)
            evaluate(55)
            Thread.sleep(500)
            assertFalse(active())
            evaluate(45)
            evaluate(51)
            awaitState(true)
        } finally {
            manager.cancel(WSOL,15)
            prefs.edit().clear().commit()
        }
    }
}
