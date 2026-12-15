package com.myna.player

/** Calendar sums on local days (days since 1970-01-01), so screens need no date library. */
object Days {
    const val MS = 86_400_000L

    /** Year, month (1-12) and day of [day]. */
    fun civil(day: Long): Triple<Int, Int, Int> {
        val z = day + 719_468
        val era = z.floorDiv(146_097L)
        val doe = z - era * 146_097
        val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
        return Triple((yoe + era * 400 + if (m <= 2) 1 else 0).toInt(), m, (doy - (153 * mp + 2) / 5 + 1).toInt())
    }

    /** The day number of a date. A month outside 1-12 rolls into the next or last year. */
    fun of(y: Int, m: Int, d: Int): Long {
        val yy = y + (m - 1).floorDiv(12)
        val mm = (m - 1).mod(12) + 1
        val a = (if (mm <= 2) yy - 1 else yy).toLong()
        val era = a.floorDiv(400L)
        val yoe = a - era * 400
        val doy = (153 * (mm + if (mm > 2) -3 else 9) + 2) / 5 + d - 1
        return era * 146_097 + yoe * 365 + yoe / 4 - yoe / 100 + doy - 719_468
    }

    val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
}

/** The local day a moment falls on. */
fun Platform.dayOf(ms: Long) = (ms + zone(ms)).floorDiv(Days.MS)

/** The days Your stats covers, first and last included, and the days to compare them with. [from] null is all time. */
data class StatSpan(val label: String, val from: Long?, val to: Long, val before: Pair<Long, Long>? = null, val beforeName: String = "") {
    companion object {
        /** The ready-made choices for [today]. */
        fun choices(today: Long): List<StatSpan> {
            val (y, m, d) = Days.civil(today)
            val first = Days.of(y, m, 1)
            val last = Days.of(y, m - 1, 1)
            return listOf(
                // So far this month against the same number of days last month.
                StatSpan("This month", first, today, last to minOf(last + d - 1, first - 1), "last month by now"),
                StatSpan("Last month", last, first - 1, Days.of(y, m - 2, 1) to last - 1, "the month before"),
                StatSpan("$y", Days.of(y, 1, 1), today, Days.of(y - 1, 1, 1) to Days.of(y - 1, m, d), "last year by now"),
                StatSpan("All time", null, today),
            )
        }
    }
}

/** What was played between two days. */
class Listening(all: List<Play>, private val zone: (Long) -> Long, from: Long?, to: Long) {
    private fun local(p: Play) = p.at + zone(p.at)

    val rows = if (from == null) all else all.filter { it.at > 0 && local(it).floorDiv(Days.MS) in from..to }
    val minutes = rows.sumOf { it.ms } / 60_000
    val songs: List<Pair<Play, Int>> = rows.groupBy { it.key }.map { it.value.first() to it.value.size }.sortedByDescending { it.second }
    val artists: List<Pair<String, Int>> = rows.filter { it.artist != "Unknown artist" }.count { it.artist }
    val genres: List<Pair<String, Int>> = rows.filter { it.genre.isNotEmpty() }.count { it.genre }
    /** Plays in each hour of the day. */
    val hours = IntArray(24).also { h -> rows.forEach { if (it.at > 0) h[(local(it).mod(Days.MS) / 3_600_000).toInt()]++ } }
    /** Minutes on each day. */
    val days: Map<Long, Long> = rows.filter { it.at > 0 }.groupBy { local(it).floorDiv(Days.MS) }.mapValues { d -> d.value.sumOf { it.ms } / 60_000 }

    private fun List<Play>.count(by: (Play) -> String) = groupingBy(by).eachCount().toList().sortedByDescending { it.second }
}

/** The play's song, however it was written. */
val Play.key get() = "${title.lowercase()}|${artist.lowercase()}"
