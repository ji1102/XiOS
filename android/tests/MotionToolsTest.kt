package cn.xios.xizai

import cn.xios.xizai.GardenArt.Pose
import kotlin.random.Random

fun main() {
    val random = Random(314)
    val motion = GardenMotion(random)
    motion.start(0, Pose.IDLE, false)
    check(motion.sample(2999).pose == Pose.IDLE)
    val actions = (0L..480000L step 125L).map { motion.sample(it) }
        .filter { it.step == 0 && it.pose != Pose.IDLE }.map { it.pose }
    check(actions.size >= 25 && actions.zipWithNext().none { it.first == it.second })
    check(actions.take(25).chunked(5).all { it.toSet() == GardenMotion.tricks.toSet() })
    check(GardenMotion.tricks.size == Protocol.ACTION_NAMES.size)
    motion.start(0,Pose.PAT,false)
    check(motion.sample(2875) == GardenMotion.Frame(Pose.PAT,23))
    check(motion.sample(3000).pose == Pose.IDLE)
    motion.start(0,Pose.SLEEP,true)
    check((0L..60000L step 125L).all { motion.sample(it).pose == Pose.SLEEP })
    motion.start(0,Pose.YAWN,true)
    motion.start(200,Pose.WAVE,true)
    check(motion.sample(325) == GardenMotion.Frame(Pose.WAVE,1))
    check(motion.sample(3200).pose == Pose.SLEEP)
    println("PASS idle bag, sleep, interrupt and settle")

    var saved: String? = null
    fun open() = AnswerBook(saved,random) { saved = it }
    var deck = open()
    var last = ""
    repeat(10) {
        val seen = mutableSetOf<String>()
        repeat(200) { i ->
            if (i%11 == 0) deck = open()
            val answer = deck.turn()
            check(answer != last && seen.add(answer) && deck.opened == i+1)
            check(pagesOfAnswers[deck.page!!] == answer && answer.isNotBlank())
            last = answer
        }
    }
    saved = "malformed"
    check(open().opened == 0)
    for (count in 1..6) {
        repeat(200) {
            val dice = rollDice(count,random)
            check(dice.size == count && dice.all { it in 1..6 })
        }
    }
    check(runCatching { rollDice(0) }.isFailure && runCatching { rollDice(7) }.isFailure)
    check(runCatching { drawNumber(0,0) }.isFailure && runCatching { drawNumber(0,-1) }.isFailure)
    check(List(100) { drawNumber(-1,1,random) }.toSet() == setOf(-1,0,1))
    check(List(100) { drawNumber(Int.MAX_VALUE-1,Int.MAX_VALUE,random) }.toSet().size == 2)
    drawNumber(Int.MIN_VALUE,Int.MAX_VALUE,random)
    println("PASS 2000 pages with restarts, dice and integer boundaries")
}
