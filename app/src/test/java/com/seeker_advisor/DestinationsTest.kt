package com.seeker_advisor

import com.seeker_advisor.core.Destinations
import org.junit.Assert.*
import org.junit.Test

class DestinationsTest {
    @Test fun everyModuleHasOneRoute() {
        val titles = listOf("Crypto Radar", "Token Guard", "Recovery", "Market Pulse")
        assertEquals(titles, Destinations.modules.map { it.title })
        titles.forEach { assertEquals(it, Destinations.resolve(it)?.title) }
    }

    @Test fun homeAndUnknownRoutesHaveNoActiveModule() {
        assertNull(Destinations.resolve(null))
        assertNull(Destinations.resolve("missing"))
    }
}
