package com.bharti.pro.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Firestore ka ek record: Map. Ye helper usse number/text nikaalte hain, web app jaise hi dheele niyam se. */
typealias Doc = Map<String, Any?>

fun Doc.str(key: String): String {
    val v = this[key] ?: return ""
    return when (v) {
        is String -> v
        is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
        else -> v.toString()
    }
}

fun Doc.num(key: String): Double = anyNum(this[key])

fun anyNum(v: Any?): Double = when (v) {
    null -> 0.0
    is Number -> v.toDouble().let { if (it.isNaN()) 0.0 else it }
    is String -> v.trim().replace(",", "").toDoubleOrNull() ?: leadingNum(v)
    is Boolean -> if (v) 1.0 else 0.0
    else -> 0.0
}

// JS parseFloat jaisa: "12.5g" -> 12.5
private fun leadingNum(s: String): Double {
    val m = Regex("^\\s*-?\\d+(\\.\\d+)?").find(s) ?: return 0.0
    return m.value.trim().toDoubleOrNull() ?: 0.0
}

@Suppress("UNCHECKED_CAST")
fun Doc.list(key: String): List<Doc> =
    (this[key] as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()

@Suppress("UNCHECKED_CAST")
fun Doc.map(key: String): Doc? = this[key] as? Map<String, Any?>

object Fmt {
    val zone: ZoneId = ZoneId.systemDefault()
    private val inLocale = Locale("en", "IN")

    /** ₹1,23,456 (Indian grouping) */
    fun rs(v: Double, decimals: Boolean = false): String {
        val neg = v < 0
        val a = abs(v)
        val whole = if (decimals) a.toLong() else a.roundToLong()
        val s = indian(whole)
        val dec = if (decimals) {
            val f = ((a - a.toLong()) * 100).roundToLong()
            if (f > 0) "." + f.toString().padStart(2, '0') else ""
        } else ""
        return (if (neg) "-₹" else "₹") + s + dec
    }

    fun indian(n: Long): String {
        val s = n.toString()
        if (s.length <= 3) return s
        val last3 = s.takeLast(3)
        var rest = s.dropLast(3)
        val parts = ArrayList<String>()
        while (rest.length > 2) { parts.add(0, rest.takeLast(2)); rest = rest.dropLast(2) }
        if (rest.isNotEmpty()) parts.add(0, rest)
        return parts.joinToString(",") + "," + last3
    }

    /** Lakh/crore chhota roop: ₹12.4L */
    fun short(v: Double): String {
        val a = abs(v)
        val sign = if (v < 0) "-" else ""
        return when {
            a >= 1_00_00_000 -> sign + "₹" + trim(a / 1_00_00_000) + " Cr"
            a >= 1_00_000 -> sign + "₹" + trim(a / 1_00_000) + " L"
            a >= 1_000 -> sign + "₹" + trim(a / 1_000) + "K"
            else -> rs(v)
        }
    }

    private fun trim(d: Double): String {
        val s = String.format(Locale.US, "%.2f", d)
        return s.trimEnd('0').trimEnd('.')
    }

    fun wt(v: Double): String = String.format(Locale.US, "%.3f g", v)

    /** Web app me date kabhi ISO ("2026-12-20T03:08:34.000Z"), kabhi "2026-12-20" hoti hai. */
    fun parse(v: Any?): LocalDateTime? {
        if (v == null) return null
        if (v is LocalDateTime) return v
        if (v is LocalDate) return v.atStartOfDay()
        if (v is com.google.firebase.Timestamp) return LocalDateTime.ofInstant(v.toDate().toInstant(), zone)
        if (v is Number) return LocalDateTime.ofInstant(Instant.ofEpochMilli(v.toLong()), zone)
        val s = v.toString().trim()
        if (s.isEmpty()) return null
        return try {
            when {
                s.contains('T') && (s.endsWith("Z") || Regex("[+-]\\d{2}:\\d{2}$").containsMatchIn(s)) ->
                    LocalDateTime.ofInstant(Instant.parse(normalizeIso(s)), zone)
                s.contains('T') -> LocalDateTime.parse(s.take(19))
                Regex("^\\d{4}-\\d{2}-\\d{2}").containsMatchIn(s) -> LocalDate.parse(s.take(10)).atStartOfDay()
                else -> null
            }
        } catch (e: Exception) {
            try { LocalDate.parse(s.take(10)).atStartOfDay() } catch (_: Exception) { null }
        }
    }

    private fun normalizeIso(s: String): String =
        if (s.endsWith("Z")) s else Instant.from(DateTimeFormatter.ISO_OFFSET_DATE_TIME.parse(s)).toString()

    fun day(v: Any?): LocalDate? = parse(v)?.toLocalDate()

    private val dShort = DateTimeFormatter.ofPattern("dd MMM yyyy", inLocale)
    private val dNoYear = DateTimeFormatter.ofPattern("dd MMM", inLocale)
    private val tShort = DateTimeFormatter.ofPattern("hh:mm a", inLocale)
    private val dFull = DateTimeFormatter.ofPattern("EEEE, dd MMMM", inLocale)

    fun date(v: Any?): String = parse(v)?.format(dShort) ?: "-"
    fun dateNoYear(v: Any?): String = parse(v)?.format(dNoYear) ?: "-"
    fun time(v: Any?): String = parse(v)?.let { if (it.hour == 0 && it.minute == 0) "" else it.format(tShort).uppercase() } ?: ""
    fun dayTitle(d: LocalDate): String = when (d) {
        LocalDate.now() -> "Aaj"
        LocalDate.now().minusDays(1) -> "Kal"
        else -> d.format(dShort)
    }
    fun fullToday(): String = LocalDate.now().format(dFull)
}
