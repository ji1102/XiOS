package cn.xios.xizai

import java.time.LocalDate

data class FocusCount(val rounds: Long, val minutes: Long) {
    init {
        require(rounds >= 0 && minutes >= 0)
    }
}

data class FocusRecord(val day: LocalDate, val last: FocusCount, val today: FocusCount)

data class FocusUpdate(val record: FocusRecord, val catchUp: FocusCount?, val reset: Boolean)

// C3 没有每轮的日期。跨日增量只用于重连小结，不归到当天。
fun syncFocus(
    prev: FocusRecord?,
    day: LocalDate,
    current: FocusCount,
    firstInConnection: Boolean
): FocusUpdate {
    if (prev == null) {
        return FocusUpdate(FocusRecord(day, current, FocusCount(0, 0)), null, false)
    }

    val rolledBack = current.rounds < prev.last.rounds || current.minutes < prev.last.minutes
    if (rolledBack) {
        return FocusUpdate(FocusRecord(day, current, FocusCount(0, 0)), null, true)
    }

    val delta = FocusCount(
        current.rounds - prev.last.rounds,
        current.minutes - prev.last.minutes
    )
    val today = if (day == prev.day) {
        FocusCount(
            Math.addExact(prev.today.rounds, delta.rounds),
            Math.addExact(prev.today.minutes, delta.minutes)
        )
    } else {
        FocusCount(0, 0)
    }
    val catchUp = if (firstInConnection && delta.rounds > 0) delta else null
    return FocusUpdate(FocusRecord(day, current, today), catchUp, false)
}

data class GoalProgress(val percent: Int, val left: Long, val reached: Boolean)

fun goalProgress(rounds: Long, target: Int): GoalProgress {
    require(rounds in 0..4_294_967_295L)
    require(target in 1..12)
    val reached = rounds >= target
    return GoalProgress(
        percent = if (reached) 100 else (rounds * 100 / target).toInt(),
        left = if (reached) 0 else target - rounds,
        reached = reached
    )
}

fun weeklyTotal(days: Map<LocalDate, FocusCount>, today: LocalDate): FocusCount {
    var rounds = 0L
    var minutes = 0L
    for ((day, count) in days) {
        if (today.toEpochDay() - day.toEpochDay() in 0L..6L) {
            rounds += count.rounds
            minutes += count.minutes
        }
    }
    return FocusCount(rounds, minutes)
}

// 0.1.3 只有本机日期、基线及展示字符串。仅在升级时为已记住的设备读取一次。
private val oldEntry = Regex("""(\d{4}-\d\d-\d\d)：\+(\d+) 轮，\+(\d+) 分钟""")

fun legacyDays(old: Map<String, *>): Map<LocalDate, FocusCount> = buildMap {
    for ((key, value) in old) {
        if (!key.startsWith("log_") || value !is String) continue
        val (date, rounds, minutes) = oldEntry.matchEntire(value)?.destructured ?: continue
        if (key != "log_$date") continue
        val day = runCatching { LocalDate.parse(date) }.getOrNull() ?: continue
        put(day, FocusCount(rounds.toUIntOrNull()?.toLong() ?: continue,
                            minutes.toUIntOrNull()?.toLong() ?: continue))
    }
}

fun legacyRecord(old: Map<String, *>, day: LocalDate, count: FocusCount?): FocusRecord? {
    val r = old["base_rounds_$day"] as? Long ?: return null
    val m = old["base_min_$day"] as? Long ?: return null
    val delta = count ?: FocusCount(0, 0)
    if (r !in 0..(UInt.MAX_VALUE.toLong() - delta.rounds) ||
        m !in 0..(UInt.MAX_VALUE.toLong() - delta.minutes)) return null
    return FocusRecord(day, FocusCount(r + delta.rounds, m + delta.minutes), delta)
}
