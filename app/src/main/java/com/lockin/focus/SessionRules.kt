package com.lockin.focus

object SessionRules {
    fun isDurationAllowed(minutes: Int) = minutes in 1..240
}
