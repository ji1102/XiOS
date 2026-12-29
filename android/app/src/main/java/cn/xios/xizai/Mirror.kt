package cn.xios.xizai

import cn.xios.xizai.companion.*

/** 使用已经按日封顶的三条路线，不记录新事件。 */
internal class Mirror(private val spirit: Spirit, growth: Growth, private val sleeping: Boolean) {
    private val adult = growth.adult
    private val close = growth.score(Route.CLOSE)
    private val total = Route.values().sumOf { growth.score(it).toLong() }
    private val flowers = listOf(1,3,7,15,30).count { total >= it }
    val stats get() = "亲密 $close   ·   花朵 $flowers/5"
    val summary get() = "${spirit.nameZh}   ·   $stats"

    fun frame(pose: GardenArt.Pose = if (sleeping) GardenArt.Pose.SLEEP else GardenArt.Pose.IDLE,
              wake: Boolean = false, localSecond: Int = Daylight.localSecond()) = ByteArray(16).apply {
        this[0] = 2
        this[1] = spirit.ordinal.toByte()
        this[2] = (adult?.let { it.ordinal + 1 } ?: 0).toByte()
        this[3] = if (sleeping) 1 else 0
        for (i in 0..3) this[4+i] = (close ushr (8*i)).toByte()
        this[8] = flowers.toByte()
        this[9] = pose.ordinal.toByte()
        this[10] = if (wake) 1 else 0
        setTime(this, localSecond)
    }

    companion object {
        // 分钟加一，区分午夜与旧版的全零尾部。排队后的帧也可在写出前校时。
        fun setTime(frame: ByteArray, localSecond: Int) {
            require(localSecond in 0 until 86_400)
            val code = localSecond / 60 + 1
            frame[11] = code.toByte()
            frame[12] = (code ushr 8).toByte()
            frame[13] = (localSecond % 60).toByte()
        }
    }
}
