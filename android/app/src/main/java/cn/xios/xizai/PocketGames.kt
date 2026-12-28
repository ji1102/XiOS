package cn.xios.xizai

import kotlin.random.Random

/** 一轮洗一次牌。页码顺序和已读位置一起保存，下一轮首张避开上轮最后一张。 */
internal class AnswerBook(
    snapshot: String?,
    private val random: Random = Random.Default,
    private val persist: (String) -> Unit
) {
    val size = pagesOfAnswers.size
    private val order = pagesOfAnswers.indices.toMutableList()
    var opened = 0
        private set
    val page get() = order.getOrNull(opened-1)
    init {
        val values = snapshot?.split(',')?.map { it.toIntOrNull() ?: -1 }.orEmpty()
        if (values.size == size+1 && values.first() in 1..size &&
            values.drop(1).sorted() == order) {
            opened = values.first()
            order.clear()
            order.addAll(values.drop(1))
        }
    }

    fun turn(): String {
        if (opened == 0 || opened == size) {
            val old = page
            order.shuffle(random)
            if (order.first() == old) {
                val i = random.nextInt(1,size)
                order[0] = order[i]
                order[i] = requireNotNull(old)
            }
            opened = 0
        }
        val answer = pagesOfAnswers[order[opened++]]
        persist("$opened," + order.joinToString(","))
        return answer
    }
}

internal fun rollDice(count: Int, random: Random = Random.Default): List<Int> {
    require(count in 1..6)
    return List(count) { random.nextInt(1,7) }
}

internal fun drawNumber(low: Int, high: Int, random: Random = Random.Default): Int {
    require(low < high)
    return random.nextLong(low.toLong(), high.toLong() + 1L).toInt()
}
