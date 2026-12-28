package cn.xios.xizai

import java.awt.image.BufferedImage
import java.io.DataInputStream
import java.io.File
import javax.imageio.ImageIO

// 参数为 tool_peer 可执行文件和输出的方屏预览图。
fun main(args: Array<String>) {
    val rev = 0xfedcba98L
    val proc = ProcessBuilder(args[0]).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    val send = proc.outputStream.bufferedWriter()
    val receive = DataInputStream(proc.inputStream.buffered())
    var count = 0
    fun test(result: ToolResult, kind: Int, ms: Int = -1, code: Int = 200,
             edit: (ByteArray) -> Unit = {}) {
        val b = result.encode(rev)
        check(b.size == 16 && b[0].toInt() == 1 && b[5].toInt() == kind && Protocol.matchesRevision(b,rev))
        edit(b)
        send.write("$code $ms " + b.joinToString(" ") { (it.toInt() and 255).toString() } + "\n")
        count++
    }
    fun hex(values: List<Int>) = ToolResult.hex(values.map { n -> Cast(List(3) { it < n }) })
    test(ToolResult.clear(),0)
    val coin = ToolResult.coin(true)
    check(coin.encode(rev)[6].toInt() == 1)
    test(coin,1,code=409) { it[1]++ }
    for ((i,value) in listOf(0 to 2, 5 to 9, 6 to 2, 15 to 1))
        test(coin,1,code=400) { it[i] = value.toByte() }
    test(ToolResult.dice(listOf(1,7)),3,code=400)
    test(ToolResult.dice(emptyList()),3,code=400)
    test(ToolResult.page(200),4,code=400)
    test(ToolResult.lot(60),5,code=400)
    test(ToolResult.cup(MoonBlocks(false,false)),6,code=400) { it[6] = 4 }
    test(hex(listOf(2)),7,code=400) { it[7] = 4 }
    test(hex(List(7) { 1 }),7,code=400)
    val day = ToolResult.day(dailyTips(2026,12,3,false))
    test(day,8,code=400) { it[6] = 0x64 }
    test(day,8,code=400) { it[8] = it[7] }
    test(day,8,code=400) { it[7] = 44 }
    test(day,8,code=400) { it[12] = 40 }
    for (i in pagesOfAnswers.indices) test(ToolResult.page(i),4)
    for (i in gardenLots.indices) test(ToolResult.lot(i),5)
    for (i in 0..3) test(ToolResult.cup(MoonBlocks(i and 1 != 0, i and 2 != 0)),6)
    for (n in listOf(Int.MIN_VALUE,-44,0,42,1000,99999,Int.MAX_VALUE)) {
        val result = ToolResult.number(n)
        val b = result.encode(rev)
        check((0..3).fold(0) { x,i -> x or ((b[i+6].toInt() and 255) shl (8*i)) } == n)
        test(result,2)
    }
    for (n in 1..6) {
        test(ToolResult.dice((1..n).toList()),3)
        test(hex(List(n) { it%4 }),7)
    }
    for (i in 0..4095) test(hex(List(6) { (i shr (2*it)) and 3 }),7)
    for (i in 1..30) test(ToolResult.day(dailyTips(2026,12,i,false)),8)

    // 方屏使用最近邻放大，不添加手机字体、滤镜或示意内容。
    val sheet = BufferedImage(4*248+8,3*248+8,BufferedImage.TYPE_INT_RGB)
    var index = 0
    fun frame(result: ToolResult, kind: Int, ms: Int = 1200) {
        test(result,kind,ms)
        send.flush()
        val baseX = 8+index%4*248
        val baseY = 8+index/4*248
        for (y in 0 until 120) for (x in 0 until 120) {
            val rgb = (receive.readUnsignedByte() shl 16) or
                (receive.readUnsignedByte() shl 8) or receive.readUnsignedByte()
            for (dy in 0..1) for (dx in 0..1) sheet.setRGB(baseX+2*x+dx,baseY+2*y+dy,rgb)
        }
        index++
    }
    val reading = hex(listOf(3,2,1,1,2,0))
    frame(coin,1)
    frame(ToolResult.lot(0),5)
    frame(reading,7)
    frame(ToolResult.number(86),2)
    frame(ToolResult.coin(false),1)
    frame(ToolResult.lot(53),5)
    frame(reading,7,5200)
    frame(ToolResult.dice(listOf(2,6,1,4,5,3)),3)
    frame(ToolResult.page(0),4)
    frame(ToolResult.cup(MoonBlocks(false,true)),6)
    frame(day,8)
    frame(day,8,7200)
    send.close()
    check(proc.waitFor() == 0 && receive.read() == -1)
    ImageIO.write(sheet,"png",File(args[1]))
    println("$count tool frames passed, $index screenshots")
}
