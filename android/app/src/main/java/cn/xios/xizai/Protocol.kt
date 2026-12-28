package cn.xios.xizai

object Protocol {
    const val SERVICE_UUID = "24a10001-4ada-4cee-a57a-e6be5d01c311"
    const val CHAR_STATUS_UUID = "24a10003-4ada-4cee-a57a-e6be5d01c311"
    const val CHAR_CMD_UUID = "24a10004-4ada-4cee-a57a-e6be5d01c311"
    const val CHAR_GARDEN_UUID = "24a10005-4ada-4cee-a57a-e6be5d01c311"
    const val CHAR_TOOL_UUID = "24a10006-4ada-4cee-a57a-e6be5d01c311"

    val ACTION_NAMES = arrayOf("打哈欠", "伸懒腰", "张望", "偷看", "揉脸")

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

    enum class Cue(val label: String) {
        QUIET("安静待着"), ASK_PAT("想被摸摸头"), ASK_WAVE("在等你打招呼"),
        GOT_PAT("收到了摸摸头"), GOT_WAVE("收到了招呼")
    }
    data class Garden(val cue: Cue, val stage: Int, val flowers: Int, val affinity: Long,
                      val pats: Int, val waves: Int)

    fun parseGarden(data: ByteArray, revision: Long): Garden? {
        if (data.size != 16 || data[0].toInt() != 1 || u32(data, 4) != revision) return null
        val cue = Cue.values().getOrNull(data[1].toInt()) ?: return null
        val stage = data[2].toInt()
        val flowers = data[3].toInt()
        if (stage !in 1..5 || flowers !in 0..5) return null
        return Garden(cue, stage, flowers, u32(data, 8), u16(data, 12), u16(data, 14))
    }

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
