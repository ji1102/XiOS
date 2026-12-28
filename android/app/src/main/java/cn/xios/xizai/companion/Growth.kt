package cn.xios.xizai.companion

import java.io.Serializable
import java.time.LocalDate
import kotlin.random.Random

enum class Route { CLOSE, COMPANY, EXPLORE }

enum class Spirit(
    val nameZh: String, val line: String, val social: Int, val curiosity: Int,
    val wake: Int, val forms: List<String>
) {
    SUN("熹仔", "分你一半阳光！", 85, 55, 6, listOf("暖灯", "日冕", "曜翼")),
    WIND("飒飒", "猜猜叶子飞去哪儿？", 70, 90, 7, listOf("铃风", "和风", "逐风")),
    CLOUD("绵绵", "来云上歇一会儿吧。", 55, 35, 9, listOf("棉糖", "月枕", "雷云")),
    WATER("汐汐", "一起听听水声吧。", 60, 80, 7, listOf("珍珠", "静湖", "星海")),
    BUD("芽兜", "给你留了一颗种子。", 40, 75, 8, listOf("花冠", "森语", "风种")),
    MOUNTAIN("岩岩", "我就在这里。", 45, 30, 6, listOf("晶心", "青山", "火山"))
}

enum class Stage { NEWBORN, CHILD, LEANING, CHOOSING, ADULT }

class Growth : Serializable {
    internal val seen = mutableSetOf<String>()
    private val daily = mutableMapOf<PairKey, Int>()
    private data class PairKey(val date: LocalDate, val route: Route) : Serializable
    private val dates = mutableSetOf<LocalDate>()
    private val totals = mutableMapOf<Route, Int>()
    val days get() = dates.size
    var adult: Route? = null
        private set
    val stage get() = when {
        adult != null -> Stage.ADULT
        days >= 15 -> Stage.CHOOSING
        days >= 8 -> Stage.LEANING
        days >= 4 -> Stage.CHILD
        else -> Stage.NEWBORN
    }
    fun score(route: Route) = totals[route] ?: 0
    internal fun history() = dates.associateWith { day -> Route.values().map { daily[PairKey(day, it)] ?: 0 } }
    internal fun restoreDay(day: LocalDate, counts: List<Int>) {
        require(counts.size == Route.values().size && counts.all { it in 0..3 } && counts.sum() > 0)
        require(dates.add(day))
        Route.values().forEach { route ->
            val n = counts[route.ordinal]
            daily[PairKey(day, route)] = n
            totals[route] = score(route) + n
        }
    }
    internal fun restoreAdult(route: Route?) {
        require(route == null || days >= 15)
        adult = route
    }
    val leaders get() = Route.values().filter { score(it) >= (totals.values.maxOrNull() ?: 0) - 1 }

    internal fun record(date: LocalDate, id: String, route: Route): Boolean {
        require(id.isNotBlank())
        // 超限事件也必须消费 ID，否则跨日重放会得到新奖励。
        if (!seen.add(id)) return false
        return recordTap(date, route)
    }

    // 仅用于 UI 点击。没有跨端重放的事件 ID，每天只存三项计数。
    internal fun recordTap(date: LocalDate, route: Route): Boolean {
        val key = PairKey(date, route)
        val count = daily[key] ?: 0
        if (count >= 3) return false
        daily[key] = count + 1
        totals[route] = score(route) + 1
        dates.add(date)
        if (stage == Stage.CHOOSING) adult = leaders.singleOrNull()
        return true
    }

    internal fun choose(route: Route): Boolean {
        if (stage != Stage.CHOOSING || route !in leaders) return false
        adult = route
        return true
    }
}

enum class Action { INVITE, ALONE, EXPLORE, SHARE, REFUSE, REST }

data class Feeling(
    val energy: Int, val mood: Int, val curiosity: Int, val safety: Int, val social: Int
) : Serializable {
    private fun Int.bound() = coerceIn(0, 100)

    fun respond(route: Route) = Feeling(
        (energy + if (route == Route.COMPANY) 12 else -10).bound(),
        (mood + 6).bound(), (curiosity + if (route == Route.EXPLORE) 8 else -2).bound(),
        (safety + 4).bound(), (social + if (route == Route.CLOSE) 9 else -3).bound()
    )

    fun recover(hours: Long, home: Feeling): Feeling {
        val step = hours.coerceIn(0, 24).toInt() * 5
        fun Int.toward(target: Int) = this + (target - this).coerceIn(-step, step)
        return Feeling(energy.toward(home.energy), mood.toward(home.mood),
            curiosity.toward(home.curiosity), safety.toward(home.safety), social.toward(home.social))
    }

    fun decide(asleep: Boolean, busy: Boolean, last: Action?, random: Random): Action {
        if (asleep || energy < 20) return Action.REST
        if (energy < 35 || safety < 30) return Action.REFUSE
        if (busy || social < 20) return Action.ALONE
        val weights = mapOf(
            Action.INVITE to social + mood, Action.SHARE to safety + mood,
            Action.ALONE to 140 - social, Action.EXPLORE to curiosity * 2
        ).filterKeys { it != last }
        var draw = random.nextInt(weights.values.sum())
        return weights.entries.first { draw -= it.value; draw < 0 }.key
    }
}
