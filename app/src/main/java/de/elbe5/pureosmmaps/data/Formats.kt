/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau mr@elbe5.de
 */

package de.elbe5.pureosmmaps.data

import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Date and duration formatting. Times are milliseconds since 1970. */
object Formats {

    fun dateString(time: Long): String =
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(time))

    fun dateTimeString(time: Long): String =
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))

    /** `yyyyMMddHHmmss`, used in file names. */
    fun fileNameString(time: Long): String =
        SimpleDateFormat("yyyyMMddHHmmss", Locale.US).format(Date(time))

    /** ISO 8601 in UTC, e.g. `2024-05-01T10:15:30Z`, as used in GPX files. */
    fun isoString(time: Long): String {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        return format.format(Date(time))
    }

    private val fractionRegex = Regex("""\.\d+""")

    /** Parses an ISO 8601 date from a GPX file. Fractional seconds are ignored. */
    fun parseIsoDate(string: String): Long? {
        val s = string.trim().replace(fractionRegex, "")
        for (pattern in listOf("yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss")) {
            try {
                val format = SimpleDateFormat(pattern, Locale.US)
                format.timeZone = TimeZone.getTimeZone("UTC")
                format.isLenient = false
                return format.parse(s)?.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    /** A duration with at most two units, e.g. `1 h 5 min` or `5 min 3 s`. */
    fun durationString(seconds: Long): String {
        if (seconds <= 0) return "0 s"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        val parts = mutableListOf<String>()
        if (h > 0) parts.add("$h h")
        if (m > 0 || h > 0) parts.add("$m min")
        if (h == 0L) parts.add("$s s")
        return parts.take(2).joinToString(" ")
    }
}

/** Escapes the XML special characters `& < > " '`. */
val String.xmlEscaped: String
    get() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&apos;")

/** Replaces all characters except ASCII letters, digits, `-` and `_` by `_`. */
val String.fileNameSafe: String
    get() = map { if (it.code < 128 && (it.isLetterOrDigit() || it == '-' || it == '_')) it else '_' }.joinToString("")
