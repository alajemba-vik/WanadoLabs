package com.wanadolabs.data.progression

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** Minutes the browser's clock is behind UTC (JavaScript counts the other way round). */
private fun minutesBehindUtc(): Int = js("new Date().getTimezoneOffset()")

actual fun deviceUtcOffset(): Duration = (-minutesBehindUtc()).minutes
