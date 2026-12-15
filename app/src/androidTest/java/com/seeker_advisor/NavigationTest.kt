package com.seeker_advisor

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class NavigationTest {
    companion object {
        init {
            // Emulator Ethernet can remain online in airplane mode. Fail closed
            // before launching any activity in this offline instrumentation process.
            java.net.URL.setURLStreamHandlerFactory { protocol ->
                if (protocol != "https") null else object : java.net.URLStreamHandler() {
                    override fun openConnection(url: java.net.URL): java.net.URLConnection =
                        object : java.net.HttpURLConnection(url) {
                            override fun connect(): Unit = throw java.net.UnknownHostException("Offline navigation test")
                            override fun getResponseCode(): Int = throw java.net.UnknownHostException("Offline navigation test")
                            override fun disconnect() {}
                            override fun usingProxy() = false
                        }
                }
            }
        }
    }

    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    // Only the instrumentation APK injects an in-memory status for offline UI tests.
    private fun tester() {
        ui.runOnIdle {
            val daily=androidx.lifecycle.ViewModelProvider(ui.activity)[MainViewModel::class.java].daily
            daily.reset()
            com.seeker_advisor.core.SecureGateway.access.value=true
            daily.tick=android.os.SystemClock.elapsedRealtime()
            daily.pass=Pass(org.json.JSONObject().put("now",1L).put("until",86400001L)
                .put("authorized",true).put("jury",true),daily.tick)
        }
        ui.waitForIdle()
    }

    private fun frame(i:Int) {
        ui.waitForIdle()
        Thread.sleep(400)
        val automation=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            automation.executeShellCommand("screencap -p /sdcard/Download/checkin$i.png")
        ).use { it.readBytes() }
    }

    @Test fun expireAndKeepDataInRomanianLightTheme() {
        tester()
        val vm=androidx.lifecycle.ViewModelProvider(ui.activity)[MainViewModel::class.java]
        val s=vm.session
        val old=listOf("theme","language","favorites").associateWith { s.get(it) }
        try {
            ui.runOnIdle {
                s.put("theme","light")
                s.put("language","ro")
                s.put("favorites",WSOL)
                RadarMonitor.schedule(ui.activity,true)
                s.go(1)
                vm.daily.pass=Pass(org.json.JSONObject().put("now",900L).put("until",900L)
                    .put("expires",900L).put("authorized",false),android.os.SystemClock.elapsedRealtime())
            }
            ui.onNodeWithText("Acces expirat").assertExists()
            ui.onNodeWithText("Efectuează check-in cu 6 SKR").assertIsNotEnabled()
            ui.onNodeWithTag("tab-1").assertDoesNotExist()
            ui.runOnIdle {
                org.junit.Assert.assertFalse(RadarMonitor.scheduled(ui.activity))
                org.junit.Assert.assertEquals(listOf(WSOL),s.list("favorites"))
            }
            ui.onNodeWithContentDescription("Setări").performClick()
            ui.onNodeWithText("ⓘ  Ghid de utilizare +").performScrollTo().assertIsDisplayed()
        } finally {
            ui.runOnIdle { old.forEach { (k,v)->s.put(k,v) } }
        }
    }

    @Test fun testPaymentDemo() {
        ui.onNodeWithText("Check in with 6 SKR").assertIsNotEnabled()
        ui.onNodeWithTag("tab-1").assertDoesNotExist()
        ui.onNodeWithText("Submission Tester Access").performScrollTo()
        frame(1)
        tester()
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onNodeWithText("Check-in Demo").performScrollTo()
        frame(2)
        ui.onNodeWithText("Check-in Demo").performClick()
        ui.onNodeWithText("Simulation only").assertIsDisplayed()
        frame(3)
        ui.onNodeWithText("Simulate check-in").performClick()
        ui.onNodeWithText("Check-in simulation successful",substring=true).assertIsDisplayed()
        frame(4)
        ui.onNodeWithText("OK").performClick()
        ui.onNodeWithText("Check-in Demo").performClick()
        ui.onNodeWithText("Decline").performClick()
        ui.onNodeWithText("Simulation declined",substring=true).assertIsDisplayed()
        ui.onNodeWithText("OK").performClick()
    }

    @Test fun openEveryModuleAndReturn() {
        tester()
        listOf("Crypto Radar","Token Guard","Recovery","Market Pulse").forEachIndexed { index,name ->
            ui.onNodeWithTag("module-${index+1}").performScrollTo().performClick()
            ui.onNodeWithTag("heading").assertTextEquals(name).assertIsDisplayed()
            ui.onNodeWithTag("tab-${index+1}").assertIsSelected()
            ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
            ui.onNodeWithText("Explore").assertExists()
        }
    }

    @Test fun watchlistOpensExactRadarMint() {
        tester()
        val s=androidx.lifecycle.ViewModelProvider(ui.activity)[MainViewModel::class.java].session
        val old=s.get("favorites")
        try {
            ui.runOnIdle { s.put("favorites",SKR); s.go(4) }
            ui.onNodeWithTag("watch-$SKR").performScrollTo().performClick()
            ui.onNodeWithTag("tab-1").assertIsSelected()
            ui.runOnIdle { org.junit.Assert.assertEquals(SKR,s.selections[1]) }
        } finally { ui.runOnIdle { s.put("favorites",old) } }
    }

    @Test fun preserveSearchAcrossTabs() {
        tester()
        ui.onNodeWithTag("tab-1").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("S")
        ui.onNodeWithTag("tab-2").performClick()
        ui.onNodeWithTag("tab-1").performClick()
        ui.onNode(hasSetTextAction()).assertTextContains("S")
    }

    @Test fun userGuideOpensInSettings() {
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onNodeWithText("ⓘ  User Guide +").performScrollTo().performClick()
        ui.onAllNodesWithText("ⓘ  Wallet and networks").onLast().performScrollTo().performClick()
        ui.onNodeWithText("SOL has no SPL mint",substring=true).performScrollTo().assertIsDisplayed()
    }

    @Test fun recoveryCardAndEditScrollToSameInvestment() {
        tester()
        val s=androidx.lifecycle.ViewModelProvider(ui.activity)[MainViewModel::class.java].session
        val old=s.holdings()
        try {
            ui.runOnIdle {
                s.save(listOf(Holding("scroll",SKR,10000.toBigDecimal(),80.toBigDecimal())))
                s.go(3)
            }
            ui.onNodeWithTag("holding-scroll").performScrollTo().performClick()
            ui.onNodeWithText("Investment").assertIsDisplayed()
            ui.onNodeWithText("Quantity held").assertIsDisplayed()
            ui.runOnIdle { org.junit.Assert.assertEquals("scroll",s.editing) }
            ui.onNodeWithText("Analyze / Edit").performScrollTo().performClick()
            ui.onNodeWithText("Investment").assertIsDisplayed()
            ui.onNodeWithText("Delete").performScrollTo().performClick()
            ui.onNodeWithText("Delete local entry?").assertIsDisplayed()
            ui.onNodeWithText("Cancel").performClick()
            ui.runOnIdle { org.junit.Assert.assertEquals(1,s.visible().size) }
        } finally { ui.runOnIdle { s.save(old) } }
    }

    @Test fun settingsAndBack() {
        tester()
        ui.onNodeWithTag("home-logo").assertIsDisplayed()
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onNodeWithText("Wallet & Settings").assertIsDisplayed()
        ui.onNodeWithTag("about-logo").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Developed by Deceneus").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Clear local data").performScrollTo().performClick()
        ui.onNodeWithText("Cancel").performClick()
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithTag("tab-0").assertIsSelected()
    }
}
