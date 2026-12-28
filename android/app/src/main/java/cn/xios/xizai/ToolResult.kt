package cn.xios.xizai

/** 方屏协议 v1 只发结果。词表索引从零开始，顺序与固件内置表一致。 */
internal class ToolResult private constructor(private val kind: Int, private val data: List<Int>) {
    fun encode(rev: Long): ByteArray = ByteArray(16).apply {
        this[0] = 1
        for (i in 0..3) this[1+i] = (rev ushr (8*i)).toByte()
        this[5] = kind.toByte()
        for (i in data.indices) this[6+i] = data[i].toByte()
    }

    companion object {
        fun clear() = ToolResult(0, emptyList())
        fun coin(heads: Boolean) = ToolResult(1, listOf(if (heads) 1 else 0))
        fun number(value: Int) = ToolResult(2, List(4) { value ushr (8*it) and 255 })
        fun dice(values: List<Int>) = ToolResult(3, listOf(values.size) + values)
        fun page(index: Int) = ToolResult(4, listOf(index))
        fun lot(index: Int) = ToolResult(5, listOf(index))
        fun cup(blocks: MoonBlocks) = ToolResult(6, listOf(
            (if (blocks.left) 1 else 0) + (if (blocks.right) 2 else 0)
        ))
        fun hex(casts: List<Cast>) = ToolResult(7, listOf(casts.size) +
            casts.map { cast -> cast.coins.count { it } })
        fun day(tips: DailyTips) = ToolResult(8, listOf(tips.good.size * 16 + tips.skip.size) +
            tips.good.map(favorable::indexOf) + tips.skip.map(avoid::indexOf))
    }
}
