package com.wanadolabs.data.progression

import java.util.TimeZone
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

actual fun deviceUtcOffset(): Duration =
    TimeZone.getDefault().getOffset(System.currentTimeMillis()).milliseconds
