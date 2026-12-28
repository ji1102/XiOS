package cn.xios.xizai

import cn.xios.xizai.companion.*
import java.io.ByteArrayOutputStream
import java.io.File

// 每帧取 App 的中央 120×100 像素。相同的像素条、小块、行、分区和帧只存一次。
private class Dictionary {
    private val seen = HashMap<String,Int>()
    val bytes = ByteArrayOutputStream()
    fun id(data: ByteArray): Int = seen.getOrPut(data.toString(Charsets.ISO_8859_1)) {
        check(seen.size < 65536)
        bytes.write(data)
        seen.size
    }
}
private fun ByteArrayOutputStream.put16(n: Int) { write(n);write(n ushr 8) }
private fun ByteArrayOutputStream.put32(n: Int) { put16(n);put16(n ushr 16) }

fun main(args: Array<String>) {
    val art = GardenArt()
    val colors = linkedMapOf<Int,Int>()
    val strips = Dictionary()
    val tiles = Dictionary()
    val groups = Dictionary()
    val rows = Dictionary()
    val bands = Dictionary()
    val frames = Dictionary()
    val index = ByteArrayOutputStream()
    val strip = ByteArray(8)
    for (spirit in Spirit.values()) for (adult in listOf(null) + Route.values()) {
        for (pose in GardenArt.Pose.values()) for (step in 0..23) {
            val pic = art.draw(spirit,adult,pose,step)
            val frame = ByteArrayOutputStream()
            val band = ByteArrayOutputStream()
            for (y in 0 until 100 step 4) {
                val line = ByteArrayOutputStream()
                for (base in 20 until 140 step 40) {
                    val group = ByteArrayOutputStream()
                    for (x in base until base+40 step 8) {
                        val tile = ByteArrayOutputStream()
                        for (dy in 0..3) {
                            for (dx in 0..7) {
                                val c = pic[(y+dy)*art.width+x+dx] and 0xffffff
                                strip[dx] = colors.getOrPut(c) { colors.size }.toByte()
                            }
                            tile.put16(strips.id(strip))
                        }
                        group.put16(tiles.id(tile.toByteArray()))
                    }
                    line.put16(groups.id(group.toByteArray()))
                }
                band.put16(rows.id(line.toByteArray()))
                if (y % 20 == 16) {
                    frame.put16(bands.id(band.toByteArray()))
                    band.reset()
                }
            }
            index.put16(frames.id(frame.toByteArray()))
        }
    }
    check(colors.size <= 256)
    val tables = listOf(index,frames.bytes,bands.bytes,rows.bytes,groups.bytes,tiles.bytes,strips.bytes)
    val file = ByteArrayOutputStream()
    var offset = tables.size * 4
    for (table in tables) { file.put32(offset);offset += table.size() }
    for (table in tables) table.writeTo(file)
    check(file.size() < 800 * 1024)
    val folder = File(args[0])
    File(folder,"spirits.dat").writeBytes(file.toByteArray())
    File(folder,"spirit_colors.inc").writeText(colors.keys.chunked(8).joinToString("\n",postfix="\n") {
        it.joinToString(",",postfix=",") { c -> "0x%06x".format(c) }
    })
    println("colors=${colors.size} bytes=${file.size()} tables=${tables.map { it.size() }}")
}
