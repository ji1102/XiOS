package cn.xios.xizai

import java.time.LocalDate
import kotlin.random.Random

internal data class GardenLot(val level: String, val title: String, val message: String)
internal val GardenLot.luck: String get() = when (level) {
    "上上签" -> "大吉"
    "上签" -> "吉"
    "中签" -> "中平"
    "下签" -> "小凶"
    "下下签" -> "凶"
    else -> error("未知签级")
}
internal data class DailyTips(val good: List<String>, val skip: List<String>)

internal fun dailyTips(year: Int, month: Int, day: Int, leap: Boolean): DailyTips {
    // 保留原工具的日期种子与选取顺序，给闰月独立的种子。
    var state = year * 10000L + month * 100 + day + if (leap) 5000 else 0
    fun next(): Int {
        state = (state * 9301 + 49297) % 233280
        return state.toInt()
    }
    fun pick(items: List<String>, minimum: Int): List<String> {
        val count = minimum + next() / 116640
        return items.map { next() to it }.sortedBy { it.first }.take(count).map { it.second }
    }
    return DailyTips(pick(favorable,4),pick(avoid,3))
}

internal enum class Cup(val title: String, val pair: String, val note: String) {
    YES("圣杯","一阴一阳","心里有了方向，就选一件小事试试吧。"),
    SMILE("笑杯","两面皆阳","我有点没听懂，换个问法试试？"),
    WAIT("阴杯","两面皆阴","先放一放，过一会儿再想也好。")
}

internal data class MoonBlocks(val left: Boolean, val right: Boolean) {
    val cup get() = when {
        left != right -> Cup.YES
        left -> Cup.SMILE
        else -> Cup.WAIT
    }
    companion object {
        fun toss(random: Random = Random.Default) = MoonBlocks(random.nextBoolean(),random.nextBoolean())
    }
}

internal data class Reading(
    val pair: String, val name: String, val palace: String, val meaning: String,
    val verdict: String, val host: Int
) {
    val guest get() = (host + 2) % 6 + 1
    val element get() = "金金火木木水土土"["乾兑离震巽坎艮坤".indexOf(palace.first())]
}

internal val lineNames = listOf("初爻","二爻","三爻","四爻","五爻","上爻")

// 沿用随缘决三枚钱的正反面约定，从初爻向上累加。
internal enum class Line(val title: String, val yang: Boolean, val moving: Boolean) {
    OLD_YIN("老阴",false,true), YIN("少阴",false,false),
    YANG("少阳",true,false), OLD_YANG("老阳",true,true)
}

internal data class Cast(val coins: List<Boolean>) {
    init { require(coins.size == 3) }
    val line = Line.values()[coins.count { it }]
    companion object {
        fun roll(random: Random = Random.Default) = Cast(List(3) { random.nextBoolean() })
    }
}

internal data class Hexagram(
    val original: Reading, val changed: Reading?, val details: List<String>
)

internal object SixLines {
    private val byPair = readings.associateBy { it.pair }
    private val spirits = listOf("青龙","朱雀","勾陈","螣蛇","白虎","玄武")
    private val start = intArrayOf(0,0,1,1,2,3,4,4,5,5)
    private val positions = mapOf(
        '乾' to "甲子甲寅甲辰壬午壬申壬戌", '兑' to "丁巳丁卯丁丑丁亥丁酉丁未",
        '离' to "己卯己丑己亥己酉己未己巳", '震' to "庚子庚寅庚辰庚午庚申庚戌",
        '巽' to "辛丑辛亥辛酉辛未辛巳辛卯", '坎' to "戊寅戊辰戊午戊申戊戌戊子",
        '艮' to "丙辰丙午丙申丙戌丙子丙寅", '坤' to "乙未乙巳乙卯癸丑癸亥癸酉"
    )
    private val relatives = listOf("兄弟","子孙","妻财","官鬼","父母")
    private val elements = "金水木火土"

    private fun reading(lines: List<Line>, change: Boolean): Reading {
        fun part(from: Int): Char {
            var bits = 0
            for (i in 0..2) {
                val line = lines[from+i]
                if (line.yang xor (change && line.moving)) bits = bits or (1 shl i)
            }
            return "坤震坎兑艮离巽乾"[bits]
        }
        return byPair.getValue("${part(3)}${part(0)}")
    }

    fun resolve(lines: List<Line>, date: LocalDate): Hexagram {
        require(lines.size == 6)
        val original = reading(lines,false)
        val changed = if (lines.any { it.moving }) reading(lines,true) else null
        val offset = date.toEpochDay() - LocalDate.of(1900,1,1).toEpochDay()
        val first = start[Math.floorMod(offset,10L).toInt()]
        val details = lines.indices.map { i ->
            // 同一卦上下相同也要分别取内、外三爻。
            val tri = original.pair[if (i < 3) 1 else 0]
            val branch = positions.getValue(tri).substring(i*2,i*2+2)
            val wx = "水土木木土火火土金金土水"["子丑寅卯辰巳午未申酉戌亥".indexOf(branch.last())]
            val relative = relatives[(elements.indexOf(wx)-elements.indexOf(original.element)+5)%5]
            val mark = when (i+1) {
                original.host -> " · 世"
                original.guest -> " · 应"
                else -> ""
            }
            "${spirits[(first+i)%6]} · $relative · $branch$wx$mark"
        }
        return Hexagram(original,changed,details)
    }
}
