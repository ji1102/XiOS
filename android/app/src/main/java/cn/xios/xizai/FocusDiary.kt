package cn.xios.xizai

import java.time.LocalDate

/** 各设备分开保存。只有日期或累计值变化才写入，断开蓝牙不删除记录。 */
class FocusDiary(values: Map<String, *>, private val save: (Map<String, Long>) -> Unit) {
    private val entries = mutableMapOf<LocalDate, FocusCount>()
    val days: Map<LocalDate, FocusCount> get() = entries
    var last: FocusRecord? = null
        private set

    init {
        for ((key, rounds) in values) {
            if (!key.startsWith("rounds_") || rounds !is Long) continue
            val day = runCatching { LocalDate.parse(key.removePrefix("rounds_")) }.getOrNull() ?: continue
            val minutes = values["minutes_$day"] as? Long ?: continue
            entries[day] = FocusCount(rounds, minutes)
        }
        val dayNumber = values["last_day"] as? Long
        val rounds = values["last_rounds"] as? Long
        val minutes = values["last_minutes"] as? Long
        if (dayNumber != null && rounds != null && minutes != null) {
            val day = LocalDate.ofEpochDay(dayNumber)
            val totals = FocusCount(rounds, minutes)
            last = FocusRecord(day, totals, entries[day] ?: FocusCount(0, 0))
        }
    }

    fun importLegacy(old: Map<String, *>, day: LocalDate) {
        if (last != null || entries.isNotEmpty()) return
        entries.putAll(legacyDays(old))
        last = legacyRecord(old, day, entries[day])
        val changes = mutableMapOf<String, Long>()
        for ((date, count) in entries) changes.saveDay(date, count)
        last?.let { changes.saveLast(it) }
        if (changes.isNotEmpty()) save(changes)
    }

    fun sync(day: LocalDate, totals: FocusCount, first: Boolean): FocusUpdate {
        val update = syncFocus(last, day, totals, first)
        val record = update.record
        if (record != last) {
            val changes = mutableMapOf<String, Long>()
            changes.saveLast(record)
            if (record.today.rounds > 0 || record.today.minutes > 0 || day in entries) {
                entries[day] = record.today
                changes.saveDay(day, record.today)
            }
            save(changes)
            last = record
        }
        return update
    }

    private fun MutableMap<String, Long>.saveLast(record: FocusRecord) {
        this["last_day"] = record.day.toEpochDay()
        this["last_rounds"] = record.last.rounds
        this["last_minutes"] = record.last.minutes
    }

    private fun MutableMap<String, Long>.saveDay(day: LocalDate, count: FocusCount) {
        this["rounds_$day"] = count.rounds
        this["minutes_$day"] = count.minutes
    }
}
