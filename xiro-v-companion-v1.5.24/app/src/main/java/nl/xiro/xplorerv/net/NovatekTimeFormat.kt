package nl.xiro.xplorerv.net

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object NovatekTimeFormat {
    fun date(now: Date = Date(), zone: TimeZone = TimeZone.getDefault()): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }.format(now)
    }

    fun time(now: Date = Date(), zone: TimeZone = TimeZone.getDefault()): String {
        return SimpleDateFormat("HH:mm:ss", Locale.US).apply { timeZone = zone }.format(now)
    }
}
