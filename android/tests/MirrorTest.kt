package cn.xios.xizai

import cn.xios.xizai.companion.*
import java.awt.image.BufferedImage
import java.io.DataInputStream
import java.io.File
import java.time.LocalDate
import javax.imageio.ImageIO

fun main(args: Array<String>) {
    val proc = ProcessBuilder(args[0],args[1]).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    val send = proc.outputStream
    val receive = DataInputStream(proc.inputStream.buffered())
    val palette = IntArray(receive.readUnsignedByte()) {
        (receive.readUnsignedByte() shl 16) or (receive.readUnsignedByte() shl 8) or receive.readUnsignedByte()
    }
    val pic = BufferedImage(752,504,BufferedImage.TYPE_INT_RGB)
    val art = GardenArt()
    val raw = ByteArray(120*120)
    var count = 0
    for (spirit in Spirit.values()) for (adult in listOf(null)+Route.values()) {
        val growth = Growth()
        val days = if (adult != null) 100 else listOf(0,1,3,7,15,30)[spirit.ordinal]
        repeat(days) {
            growth.restoreDay(LocalDate.of(2026,1,1).plusDays(it.toLong()),
                listOf(if (adult == null) 1 else 3,0,0))
        }
        growth.restoreAdult(adult)
        for (pose in GardenArt.Pose.values()) {
            val phone = Mirror(spirit,growth,pose == GardenArt.Pose.SLEEP)
            val frame = phone.frame(pose)
            check(frame[8].toInt() == if (adult == null) spirit.ordinal else 5)
            check((frame[4].toInt() and 255)+256*frame[5] == if (adult == null) days else 300)
            send.write(frame)
            send.flush()
            repeat(24) { step ->
                receive.readFully(raw)
                val expected = art.draw(spirit,adult,pose,step)
                for (y in 0..99) for (x in 0..119) {
                    val rgb = palette[raw[y*120+x].toInt() and 255]
                    check(rgb == (expected[y*art.width+20+x] and 0xffffff)) {
                        "$spirit $adult $pose $step ($x,$y)"
                    }
                }
                count++
                if (adult == null && pose == GardenArt.Pose.IDLE && step == 4) {
                    val sx = 8 + spirit.ordinal%3*248
                    val sy = 8 + spirit.ordinal/3*248
                    for (y in 0..239) for (x in 0..239)
                        pic.setRGB(sx+x,sy+y,palette[raw[y/2*120+x/2].toInt() and 255])
                }
            }
        }
    }
    send.close()
    check(proc.waitFor() == 0)
    ImageIO.write(pic,"png",File(args[2]))
    println("$count frames pixel-matched, 6 spirits, 4 forms, 11 motions, 24 frames each")
}
