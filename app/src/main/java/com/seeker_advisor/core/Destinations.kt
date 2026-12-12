package com.seeker_advisor.core

import com.seeker_advisor.feature.guard.guard
import com.seeker_advisor.feature.pulse.pulse
import com.seeker_advisor.feature.radar.radar
import com.seeker_advisor.feature.recovery.recovery

object Destinations {
    val modules = listOf(radar, guard, recovery, pulse)

    fun resolve(route: String?): Module? = modules.singleOrNull { it.title == route }
}
