package com.leanbitlab.ltvl.data

import java.util.Calendar
import java.util.TimeZone

/** Local calendar date as YYYYMMDD. */
fun dayKey(millis: Long, zone: TimeZone = TimeZone.getDefault()): Int {
    val c = Calendar.getInstance(zone).apply { timeInMillis = millis }
    return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
}

/** Bytes since the last poll. A counter lower than before means the device rebooted. */
fun counterDelta(previous: Long?, current: Long): Long = when {
    previous == null -> 0
    current < previous -> current
    else -> current - previous
}
