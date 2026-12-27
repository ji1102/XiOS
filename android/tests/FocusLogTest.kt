package cn.xios.xizai

import java.time.LocalDate

fun testFocusLog() {
    val jan31 = LocalDate.of(2025, 1, 31)
    val baseline = syncFocus(null, jan31, FocusCount(10, 100), true)
    check(!baseline.reset && baseline.catchUp == null)
    check(baseline.record.today == FocusCount(0, 0))

    val afterDisconnect = syncFocus(
        baseline.record, jan31, FocusCount(12, 130), true
    )
    check(afterDisconnect.catchUp == FocusCount(2, 30))
    check(afterDisconnect.record.today == FocusCount(2, 30))

    val nextPoll = syncFocus(
        afterDisconnect.record, jan31, FocusCount(13, 145), false
    )
    check(nextPoll.catchUp == null)
    check(nextPoll.record.today == FocusCount(3, 45))
    check(syncFocus(nextPoll.record, jan31, nextPoll.record.last, true) ==
        FocusUpdate(nextPoll.record, null, false))
    // 仍高于当天基线，但低于上一帧，也属于回退。
    val smaller = syncFocus(nextPoll.record, jan31, FocusCount(12, 150), true)
    check(smaller.reset && smaller.record.today == FocusCount(0, 0) && smaller.catchUp == null)

    val feb1 = LocalDate.of(2025, 2, 1)
    val newDay = syncFocus(nextPoll.record, feb1, FocusCount(15, 170), true)
    check(newDay.record.today == FocusCount(0, 0))
    check(newDay.catchUp == FocusCount(2, 25))
    val febPoll = syncFocus(newDay.record, feb1, FocusCount(16, 180), false)
    check(febPoll.record.today == FocusCount(1, 10))
    check(febPoll.catchUp == null)

    val rollback = syncFocus(febPoll.record, feb1, FocusCount(17, 179), true)
    check(rollback.reset && rollback.catchUp == null)
    check(rollback.record.today == FocusCount(0, 0))

    check(goalProgress(0, 4) == GoalProgress(0, 4, false))
    check(goalProgress(2, 4) == GoalProgress(50, 2, false))
    check(goalProgress(4, 4) == GoalProgress(100, 0, true))
    check(goalProgress(5, 4) == GoalProgress(100, 0, true))
    check(goalProgress(4_294_967_295L, 1) == GoalProgress(100, 0, true))
    check(goalProgress(1, 12) == GoalProgress(8, 11, false))

    val today = LocalDate.of(2025, 3, 7)
    val days = mapOf(
        LocalDate.of(2025, 2, 28) to FocusCount(100, 1000),
        LocalDate.of(2025, 3, 1) to FocusCount(1, 10),
        LocalDate.of(2025, 3, 3) to FocusCount(2, 20),
        today to FocusCount(3, 30),
        LocalDate.of(2025, 3, 8) to FocusCount(200, 2000)
    )
    check(weeklyTotal(days, today) == FocusCount(6, 60))

    check(runCatching { goalProgress(-1, 4) }.isFailure)
    check(runCatching { goalProgress(1, 0) }.isFailure)
    check(runCatching { goalProgress(1, 13) }.isFailure)

    val old = mapOf(
        "base_rounds_$jan31" to 10L, "base_min_$jan31" to 200L,
        "log_$jan31" to "$jan31：+2 轮，+35 分钟",
        "log_2025-02-30" to "2025-02-30：+1 轮，+30 分钟",
        "log_2025-01-30" to "旧版无效记录"
    )
    val known = legacyDays(old)
    check(known == mapOf(jan31 to FocusCount(2, 35)))
    val previous = legacyRecord(old, jan31, known[jan31])
    check(previous?.last == FocusCount(12, 235))
    val migrated = syncFocus(previous, jan31, FocusCount(13, 260), true)
    check(migrated.record.today == FocusCount(3, 60) && migrated.catchUp == FocusCount(1, 25))
    check(legacyRecord(old, feb1, null) == null)
    // 用内存模拟按设备保存的偏好设置。重建对象相当于 App 退出再打开。
    val file = mutableMapOf<String, Long>()
    var writes = 0
    fun reopen() = FocusDiary(file) { file.putAll(it); ++writes }
    val book = reopen()
    book.importLegacy(old, jan31)
    check(book.sync(jan31, FocusCount(13, 260), true) == migrated)
    val persisted = reopen()
    check(persisted.last == migrated.record && persisted.days[jan31] == FocusCount(3, 60))
    check(persisted.sync(jan31, FocusCount(13, 260), true).catchUp == null)
    repeat(60) { persisted.sync(jan31, FocusCount(13, 260), false) }
    check(writes == 2)
    check(persisted.sync(feb1, FocusCount(14, 275), true).catchUp == FocusCount(1, 15))
    check(reopen().last?.today == FocusCount(0, 0))
    persisted.sync(feb1, FocusCount(15, 300), false)
    check(weeklyTotal(reopen().days, feb1) == FocusCount(4, 85))
    check(persisted.sync(feb1, FocusCount(14, 300), true).reset)
    check(weeklyTotal(reopen().days, feb1) == FocusCount(3, 60))
    val other = FocusDiary(emptyMap<String, Long>()) {}
    check(other.sync(feb1, FocusCount(99, 900), true).catchUp == null && other.days.isEmpty())
    println("Goal, catch-up, seven-day window, rollback and migration OK")
}
