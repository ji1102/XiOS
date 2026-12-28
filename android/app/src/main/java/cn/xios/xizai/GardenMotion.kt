package cn.xios.xizai

import cn.xios.xizai.GardenArt.Pose
import kotlin.random.Random

/** 只负责画面。用前台经过的时间采样，暂停期间既不追帧也不产生互动。 */
class GardenMotion(private val random: Random = Random.Default) {
    companion object {
        const val FRAME_MS = 125L
        const val ACTION_FRAMES = 24
        val tricks = listOf(Pose.YAWN, Pose.STRETCH, Pose.LOOK, Pose.PEEK, Pose.CHEEK)
    }
    data class Frame(val pose: Pose, val step: Int)
    private val bag = mutableListOf<Pose>()
    private var last: Pose? = null
    private var resting = Pose.IDLE
    private var action: Pose? = null
    private var start = 0L
    private var next = 0L

    fun start(now: Long, pose: Pose, asleep: Boolean) {
        resting = if (asleep) Pose.SLEEP else Pose.IDLE
        action = pose.takeUnless { it == Pose.IDLE || it == Pose.SLEEP }
        start = now
        next = now + random.nextLong(3000,6001)
    }

    private fun nextTrick(): Pose {
        if (bag.isEmpty()) {
            bag.addAll(tricks)
            bag.shuffle(random)
            if (bag.last() == last) {
                val i = random.nextInt(bag.lastIndex)
                bag[bag.lastIndex] = bag[i]
                bag[i] = requireNotNull(last)
            }
        }
        return bag.removeAt(bag.lastIndex).also { last = it }
    }

    fun sample(now: Long): Frame {
        if (action != null && now - start >= ACTION_FRAMES * FRAME_MS) {
            action = null
            start = now
            next = now + random.nextLong(8000,18001)
        }
        if (action == null && resting == Pose.IDLE && now >= next) {
            action = nextTrick()
            start = now
        }
        val tick = (now - start).coerceAtLeast(0) / FRAME_MS
        return Frame(action ?: resting, (tick % 48).toInt())
    }
}
