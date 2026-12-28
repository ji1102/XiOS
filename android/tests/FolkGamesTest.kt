package cn.xios.xizai

import java.time.LocalDate
import kotlin.random.Random

fun main() {
    check(gardenLots.size == 60 && gardenLots.map { it.title }.toSet().size == 60)
    check(gardenLots.groupingBy { it.level }.eachCount().values.sorted() == listOf(10,10,10,10,20))
    val cups = listOf(false,true).flatMap { a ->
        listOf(false,true).map { b -> MoonBlocks(a,b).cup }
    }
    check(cups == listOf(Cup.WAIT,Cup.YES,Cup.YES,Cup.SMILE))
    val seed = Random(256)
    check(List(80) { MoonBlocks.toss(seed).cup }.toSet().size == 3)
    val days = mutableSetOf<DailyTips>()
    for (m in 1..12) for (d in 1..30) {
        val tips = dailyTips(2026,m,d,false)
        check(tips == dailyTips(2026,m,d,false))
        check(tips.good.size in 4..5 && tips.skip.size in 3..4)
        val all = tips.good + tips.skip
        check(all.size == all.toSet().size)
        days.add(tips)
    }
    check(days.size == 360 && dailyTips(2025,6,1,true) != dailyTips(2025,6,1,false))
    println("PASS 60 lots, all cup pairs, daily picks and leap month")

    // 独立从每宫的首卦逐步翻爻，核对上下卦键、八宫和世应。
    val tri = "坤震坎兑艮离巽乾"
    val palaceMasks = listOf(0,1,3,7,15,31,23,16)
    val expected = mutableMapOf<Int,Reading>()
    for ((i, name) in tri.withIndex()) {
        val palace = readings.filter { it.palace == "${name}宫" }
        check(palace.size == 8)
        for ((j, entry) in palace.withIndex()) {
            val mask = (i*9) xor palaceMasks[j]
            check(entry.pair == "${tri[mask ushr 3]}${tri[mask and 7]}") { entry.name }
            check(entry.host in 1..6 && kotlin.math.abs(entry.host-entry.guest) == 3)
            check(expected.put(mask,entry) == null)
        }
    }
    check(expected.size == 64 && expected.values.map { it.name }.toSet().size == 64)
    check(List(4) { backs -> Cast(List(3) { it < backs }).line } == Line.values().toList())
    val date = LocalDate.of(2026,12,28)
    for (base in 0..63) for (changes in 0..63) {
        val lines = List(6) { i ->
            val yang = (base and (1 shl i)) != 0
            val moving = (changes and (1 shl i)) != 0
            Line.values().single { it.yang == yang && it.moving == moving }
        }
        val result = SixLines.resolve(lines,date.plusDays(base.toLong()))
        check(result.original == expected[base])
        check(result.changed == if (changes == 0) null else expected[base xor changes])
        check(result.details.size == 6 && result.details.count { it.endsWith("世") } == 1)
        check(result.details.count { it.endsWith("应") } == 1)
    }
    val sky = SixLines.resolve(List(6) { Line.OLD_YANG },date)
    check(sky.original.name == "乾为天" && sky.changed?.name == "坤为地")
    check("甲子" in sky.details[0] && "壬午" in sky.details[3])
    val lake = SixLines.resolve(List(6) { Line.YANG }.toMutableList().apply { set(2,Line.YIN) },date)
    check(lake.original.name == "天泽履" && lake.changed == null)
    check(runCatching { SixLines.resolve(emptyList(),date) }.isFailure)
    println("PASS 64 names and palaces, 4096 line combinations, static, moving and opposite figures")
}
