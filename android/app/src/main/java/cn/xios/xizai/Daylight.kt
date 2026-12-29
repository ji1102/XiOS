package cn.xios.xizai

import java.time.LocalTime

/** 手机的当地时间是唯一时间源。四段依次为晨、昼、暮、夜，最后 15 分钟渐变。 */
internal object Daylight {
    private val starts = intArrayOf(5 * 60, 8 * 60, 17 * 60, 19 * 60)
    private const val FADE = 15

    fun localSecond(): Int = LocalTime.now().toSecondOfDay()

    fun phase(minuteOfDay: Int): Int {
        for (i in starts.indices.reversed()) if (minuteOfDay >= starts[i]) return i
        return starts.lastIndex
    }

    fun blend(minuteOfDay: Int): Int {
        for (next in starts) if (minuteOfDay < next) {
            return (minuteOfDay - (next - FADE)).coerceAtLeast(0)
        }
        return 0
    }

    fun mix(from: Int, to: Int, blend: Int): Int {
        fun channel(shift: Int): Int {
            val a = (from ushr shift) and 255
            val b = (to ushr shift) and 255
            return ((a * (FADE - blend) + b * blend + FADE / 2) / FADE) shl shift
        }
        return (255 shl 24) or channel(16) or channel(8) or channel(0)
    }
}
