package com.vanshavali.core.care

import java.time.Instant
import java.time.ZoneId

/** How an elder's daily check-in stands today. */
enum class CheckInState {
    /** They said "I'm fine" today. */
    FINE,
    /** Not yet today, but it is still before their time. */
    WAITING,
    /** Their time has passed and they have not said they are fine. */
    LATE,
    /** They asked for help, and have not said they are fine since. */
    HELP,
}

/**
 * The daily check-in: each morning an elder taps "I'm fine"; if they have not by their time
 * ([deadline] minutes after midnight), the relatives keeping an eye on them are told.
 */
object CheckIn {
    const val DEFAULT_DEADLINE = 11 * 60
    /** The times to choose from: 9, 10, 11 am, 12 noon, 2 pm. */
    val DEADLINES = listOf(9 * 60, 10 * 60, 11 * 60, 12 * 60, 14 * 60)
    const val EARLIEST = 6 * 60
    const val LATEST = 21 * 60

    /** A call for help is shown for a day, unless they say they are fine. */
    private const val HELP_SHOWN_MS = 24 * 3_600_000L

    fun state(lastOk: Long?, lastHelp: Long?, deadline: Int, now: Long, zone: ZoneId): CheckInState {
        if (lastHelp != null && (lastOk == null || lastHelp > lastOk) && now - lastHelp in 0 until HELP_SHOWN_MS) {
            return CheckInState.HELP
        }
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        if (lastOk != null && Instant.ofEpochMilli(lastOk).atZone(zone).toLocalDate() == today) return CheckInState.FINE
        val due = today.atStartOfDay(zone).plusMinutes(deadline.toLong()).toInstant().toEpochMilli()
        return if (now >= due) CheckInState.LATE else CheckInState.WAITING
    }

    /** When the elder's own phone reminds them: two hours before their time, but not before 7 am. */
    fun reminderAt(deadline: Int): Int = maxOf(7 * 60, deadline - 120)

    /** "11:00" style (24-hour) text for [minutes] after midnight. */
    fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)
}
