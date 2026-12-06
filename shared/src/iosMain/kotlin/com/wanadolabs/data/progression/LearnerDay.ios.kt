package com.wanadolabs.data.progression

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import platform.Foundation.NSDate
import platform.Foundation.NSTimeZone
import platform.Foundation.localTimeZone

actual fun deviceUtcOffset(): Duration =
    NSTimeZone.localTimeZone.secondsFromGMTForDate(NSDate()).seconds
