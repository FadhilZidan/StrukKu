package id.struku.app.domain

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")

object Rupiah {
    private val fmt = NumberFormat.getIntegerInstance(ID_LOCALE)

    /** 87400 -> "Rp87.400" */
    fun format(amount: Long): String = "Rp" + fmt.format(amount)

    /** 87400 -> "87.400" */
    fun plain(amount: Long): String = fmt.format(amount)

    /** 1_520_000 -> "Rp1,52 jt", 378_000 -> "Rp378 rb" */
    fun short(amount: Long): String = when {
        amount >= 1_000_000 -> {
            val v = amount / 1_000_000.0
            "Rp" + String.format(ID_LOCALE, if (v >= 10) "%.1f" else "%.2f", v).trimEnd('0').trimEnd(',') + " jt"
        }
        amount >= 1_000 -> "Rp" + (amount / 1_000) + " rb"
        else -> format(amount)
    }
}

object Dates {
    private val time = SimpleDateFormat("HH.mm", ID_LOCALE)
    private val dayTime = SimpleDateFormat("EEE, d MMM · HH.mm", ID_LOCALE)
    private val month = SimpleDateFormat("MMMM yyyy", ID_LOCALE)
    private val monthOnly = SimpleDateFormat("MMMM", ID_LOCALE)
    private val csv = SimpleDateFormat("yyyy-MM-dd HH:mm", ID_LOCALE)
    private val key = SimpleDateFormat("yyyy-MM", ID_LOCALE)
    private val dayMonth = SimpleDateFormat("EEEE, d MMM", ID_LOCALE)

    fun time(ts: Long): String = synchronized(this) { time.format(Date(ts)) }
    fun dayTime(ts: Long): String = synchronized(this) { dayTime.format(Date(ts)) }
    fun monthYear(ts: Long): String = synchronized(this) { month.format(Date(ts)) }.replaceFirstChar { it.uppercase() }
    fun month(ts: Long): String = synchronized(this) { monthOnly.format(Date(ts)) }.replaceFirstChar { it.uppercase() }
    fun csv(ts: Long): String = synchronized(this) { csv.format(Date(ts)) }
    /** "Senin, 3 Des" */
    fun dayMonth(ts: Long): String = synchronized(this) { dayMonth.format(Date(ts)) }.replaceFirstChar { it.uppercase() }
    fun monthKey(ts: Long): String = synchronized(this) { key.format(Date(ts)) }

    /** Awal dan akhir bulan dari [ts], dengan [offset] bulan (−1 = bulan lalu). */
    fun monthRange(ts: Long, offset: Int = 0): LongRange {
        val c = Calendar.getInstance().apply {
            timeInMillis = ts
            add(Calendar.MONTH, offset)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val start = c.timeInMillis
        c.add(Calendar.MONTH, 1)
        return start until c.timeInMillis
    }

    fun dayOfMonth(ts: Long): Int = Calendar.getInstance().apply { timeInMillis = ts }.get(Calendar.DAY_OF_MONTH)
    fun daysInMonth(ts: Long): Int = Calendar.getInstance().apply { timeInMillis = ts }.getActualMaximum(Calendar.DAY_OF_MONTH)
}
