package cn.xios.xizai

object Protocol {
    const val SERVICE_UUID = "24a10001-4ada-4cee-a57a-e6be5d01c311"
    const val CHAR_STATUS_UUID = "24a10003-4ada-4cee-a57a-e6be5d01c311"
    const val CHAR_CMD_UUID = "24a10004-4ada-4cee-a57a-e6be5d01c311"

    val ACTION_NAMES = arrayOf("打哈欠", "伸懒腰", "张望", "偷看", "揉脸")
    private val LEVEL_THRESHOLDS = intArrayOf(0, 1, 4, 12, 30)
    private val LEVEL_NAMES = arrayOf("初芽", "凝露", "微光", "晨曦", "满辉")

    data class XizaiState(
        val phase: Int,
        val paused: Boolean,
        val screenOff: Boolean,
        val remainingSec: Int,
        val rev: Long,
        val rounds: Long,
        val totalFocusMin: Long,
        val focusMin: Int,
        val restMin: Int,
        val brightness: Int,
        val screenOffMin: Int
    )

    data class LevelInfo(val level: Int, val name: String, val curBase: Int, val nextTarget: Int?, val progress: Float)

    fun parseStatus(d: ByteArray): XizaiState? {
        if (d.size != 20 || (d[0].toInt() and 0xFF) != 1) return null
        val flags = d[1].toInt() and 0xFF
        if ((flags and 0xF0) != 0 || (flags and 3) == 3) return null
        return XizaiState(
            phase = flags and 0x03,
            paused = (flags and 0x04) != 0,
            screenOff = (flags and 0x08) != 0,
            remainingSec = u16(d, 2),
            rev = u32(d, 4),
            rounds = u32(d, 8),
            totalFocusMin = u32(d, 12),
            focusMin = d[16].toInt() and 0xFF,
            restMin = d[17].toInt() and 0xFF,
            brightness = d[18].toInt() and 0xFF,
            screenOffMin = d[19].toInt() and 0xFF
        )
    }

    fun validateSettings(focusMin: Int?, restMin: Int?, brightness: Int?, screenOffMin: Int?): String? {
        if (focusMin == null || focusMin !in 1..90) return "专注时长需在 1~90 分钟"
        if (restMin == null || restMin !in 1..30) return "休息时长需在 1~30 分钟"
        if (brightness == null || brightness !in 10..100) return "屏幕亮度需在 10~100"
        if (screenOffMin == null || screenOffMin !in 0..60) return "息屏时间需在 0~60 分钟"
        return null
    }

    fun matchesRevision(cmd: ByteArray, rev: Long) = cmd.size >= 5 && u32(cmd, 1) == rev

    fun buildSimpleCmd(op: Int, rev: Long): ByteArray = ByteArray(5).apply {
        this[0] = op.toByte()
        putU32(this, 1, rev)
    }

    fun buildActionCmd(actionId: Int, rev: Long): ByteArray = ByteArray(6).apply {
        this[0] = 5
        putU32(this, 1, rev)
        this[5] = actionId.coerceIn(1, 5).toByte()
    }

    fun buildSettingsCmd(focusMin: Int, restMin: Int, brightness: Int, screenOffMin: Int, rev: Long): ByteArray =
        ByteArray(9).apply {
            this[0] = 6
            putU32(this, 1, rev)
            this[5] = focusMin.toByte()
            this[6] = restMin.toByte()
            this[7] = brightness.toByte()
            this[8] = screenOffMin.toByte()
        }

    fun levelOf(rounds: Long): LevelInfo {
        var idx = 0
        for (i in LEVEL_THRESHOLDS.indices) if (rounds >= LEVEL_THRESHOLDS[i]) idx = i
        val cur = LEVEL_THRESHOLDS[idx]
        val next = if (idx + 1 < LEVEL_THRESHOLDS.size) LEVEL_THRESHOLDS[idx + 1] else null
        val prog = if (next == null) 1f else ((rounds - cur).toFloat() / (next - cur)).coerceIn(0f, 1f)
        return LevelInfo(idx + 1, LEVEL_NAMES[idx], cur, next, prog)
    }

    private fun u16(b: ByteArray, i: Int): Int =
        (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)

    private fun u32(b: ByteArray, i: Int): Long =
        (b[i].toLong() and 0xFFL) or ((b[i + 1].toLong() and 0xFFL) shl 8) or
            ((b[i + 2].toLong() and 0xFFL) shl 16) or ((b[i + 3].toLong() and 0xFFL) shl 24)

    private fun putU32(b: ByteArray, i: Int, v: Long) {
        b[i] = (v and 0xFFL).toByte()
        b[i + 1] = ((v ushr 8) and 0xFFL).toByte()
        b[i + 2] = ((v ushr 16) and 0xFFL).toByte()
        b[i + 3] = ((v ushr 24) and 0xFFL).toByte()
    }
}
