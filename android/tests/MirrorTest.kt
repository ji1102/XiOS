package cn.xios.xizai

import cn.xios.xizai.companion.*
import java.awt.Color
import java.awt.Font
import java.awt.image.BufferedImage
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.time.LocalDate
import javax.imageio.ImageIO

private val boundaries = intArrayOf(300,480,1020,1140)

private fun checkDaylight(art: GardenArt) {
    for (minute in 0..1439) {
        val phase = when (minute) {
            in 300..479 -> 0
            in 480..1019 -> 1
            in 1020..1139 -> 2
            else -> 3
        }
        val blend = when (minute) {
            in 285..299 -> minute-285
            in 465..479 -> minute-465
            in 1005..1019 -> minute-1005
            in 1125..1139 -> minute-1125
            else -> 0
        }
        check(Daylight.phase(minute) == phase && Daylight.blend(minute) == blend) {
            "minute=$minute expected phase=$phase blend=$blend"
        }
    }
    // 固定动作帧，防止两端都沿用静态背景时逐像素比对也通过。
    for (boundary in boundaries) {
        val previous = art.draw(Spirit.SUN,null,GardenArt.Pose.IDLE,0,boundary-15).copyOf()
        for (minute in boundary-14..boundary) {
            val next = art.draw(Spirit.SUN,null,GardenArt.Pose.IDLE,0,minute)
            check(!previous.contentEquals(next)) { "unchanged gradient at minute=$minute" }
            next.copyInto(previous)
        }
    }
}

fun main(args: Array<String>) {
    val art = GardenArt()
    checkDaylight(art)
    val proc = ProcessBuilder(args[0],args[1]).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    val send = DataOutputStream(proc.outputStream.buffered())
    val receive = DataInputStream(proc.inputStream.buffered())
    val palette = IntArray(receive.readUnsignedByte()+1)
    val pic = BufferedImage(752,504,BufferedImage.TYPE_INT_RGB)
    val scenes = if (args.size > 3) BufferedImage(1180,528,BufferedImage.TYPE_INT_RGB) else null
    val labels = scenes?.createGraphics()?.apply {
        color = Color(0x17182e)
        fillRect(0,0,scenes.width,scenes.height)
        font = Font(Font.MONOSPACED,Font.BOLD,22)
        color = Color(0xffe7ac)
    }
    val raw = ByteArray(120*120)
    var count = 0

    fun sample(frame: ByteArray, second: Int?, offsets: IntArray, spirit: Spirit,
               adult: Route?, pose: GardenArt.Pose, preview: Boolean = false) {
        check(frame.size == 16 && frame[0].toInt() == 2)
        val code = if (second == null) 0 else second/60 + 1
        check((frame[11].toInt() and 255) == (code and 255) && frame[12].toInt() == (code ushr 8) &&
            frame[13].toInt() == (second ?: 0)%60 && frame[14].toInt() == 0 && frame[15].toInt() == 0) {
            "bad time encoding at second=$second"
        }
        send.write(frame)
        send.writeByte(offsets.size)
        offsets.forEach { send.writeInt(it) }
        send.flush()
        for (ms in offsets) {
            for (i in palette.indices)
                palette[i] = (receive.readUnsignedByte() shl 16) or (receive.readUnsignedByte() shl 8) or receive.readUnsignedByte()
            receive.readFully(raw)
            val minute = if (second == null) 1320 else (second + ms/1000)/60 % 1440
            val step = ms/125 % 24
            val expected = art.draw(spirit,adult,pose,step,minute)
            for (y in 0..99) for (x in 0..119) {
                val rgb = palette[raw[y*120+x].toInt() and 255]
                check(rgb == (expected[y*art.width+20+x] and 0xffffff)) {
                    "$spirit $adult $pose step=$step second=$second +${ms}ms minute=$minute ($x,$y)"
                }
            }
            count++
            // 每段渐变终点的同一次联测。左图来自手机，右图读取 C 端的真实色表、像素和进度栏。
            if (scenes != null && ms == 15*60_000 && minute in boundaries) {
                val phase = boundaries.indexOf(minute)
                val sx = 16 + phase%2*580
                val sy = 16 + phase/2*256
                for (y in 0..199) for (x in 0..319)
                    scenes.setRGB(sx+x,sy+y,expected[y/2*art.width+x/2])
                for (y in 0..239) for (x in 0..239)
                    scenes.setRGB(sx+328+x,sy+y,palette[raw[y/2*120+x/2].toInt() and 255])
                labels?.drawString("%02d:00".format(minute/60),sx,sy+229)
            }
            if (preview && step == 4) {
                val sx = 8 + spirit.ordinal%3*248
                val sy = 8 + spirit.ordinal/3*248
                for (y in 0..239) for (x in 0..239)
                    pic.setRGB(sx+x,sy+y,palette[raw[y/2*120+x/2].toInt() and 255])
            }
        }
    }

    // 每个场景只发一次时间基准。跨日继续走到次日清晨，避免午夜两侧同为夜色掩盖错误。
    val clock = Mirror(Spirit.SUN,Growth(),false)
    fun sync(second: Int?, vararg offsets: Int) {
        val frame = clock.frame(localSecond = second ?: 0)
        if (second == null) frame.fill(0,11,16)
        sample(frame,second,offsets,Spirit.SUN,null,GardenArt.Pose.IDLE)
    }
    for (boundary in boundaries) {
        sync((boundary-15)*60, *IntArray(16) { it*60_000 })
        sync(boundary*60-1,0,999,1000,1125)
    }
    sync(86399,0,999,1000,18_000_999,18_001_000)
    sync(0,0,18_000_000)
    sync(12*3600,0)
    sync(null,0,12*3_600_000)
    sync(6*3600,0)
    val clockFrames = count
    val offsets = IntArray(24) { it*125 }
    val minutes = intArrayOf(1320,300,480,1020)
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
            val second = minutes[pose.ordinal%4]*60
            val frame = phone.frame(pose,localSecond = second)
            check(frame[8].toInt() == if (adult == null) spirit.ordinal else 5)
            check((frame[4].toInt() and 255)+256*frame[5] == if (adult == null) days else 300)
            sample(frame,second,offsets,spirit,adult,pose,adult == null && pose == GardenArt.Pose.IDLE)
        }
    }
    send.close()
    check(proc.waitFor() == 0)
    check(count-clockFrames == 6336)
    ImageIO.write(pic,"png",File(args[2]))
    if (scenes != null) {
        labels?.dispose()
        ImageIO.write(scenes,"png",File(args[3]))
    }
    println("${count-clockFrames} motion + $clockFrames clock frames pixel-matched, 1440 minutes checked")
}
