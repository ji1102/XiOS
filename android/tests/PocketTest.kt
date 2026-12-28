package cn.xios.xizai

import cn.xios.xizai.companion.*
import java.awt.image.BufferedImage
import java.io.File
import java.time.*
import javax.imageio.ImageIO

fun main(args: Array<String>) {
    val data = mutableMapOf<String, String>()
    val store = PocketStore(data::get) { id, value -> data[id] = value }
    val start = Instant.parse("2026-01-01T12:00:00Z")
    fun open(s: Spirit, days: Long = 0) = Pet(s.name, s,
        Clock.fixed(start.plus(Duration.ofDays(days)), ZoneOffset.UTC), 45, store)
    for (spirit in Spirit.values()) {
        val a = open(spirit)
        check(a.notes().isEmpty())
        repeat(3) { check(a.tap(Route.CLOSE)) }
        a.remember("name", Kind.PROFILE, spirit.nameZh, confirmed = true)
        a.later(start.plusSeconds(3600))
        a.save()
        val b = open(spirit)
        check(b.paused && !b.tap(Route.CLOSE) && b.feeling == a.feeling)
        check(b.notes().single().text == spirit.nameZh)
        b.forget("name")
        b.save()
        check(open(spirit).notes().isEmpty())
        for (day in 1L..14L) {
            val next = open(spirit, day)
            check(!next.paused && next.tap(Route.CLOSE))
            next.save()
        }
        val adult = open(spirit, 15)
        check(adult.form == spirit.forms[0] && adult.growth.days == 15)
        check(adult.interact("id", Route.EXPLORE))
        adult.remember("plan",Kind.PLAN,"test",true,due = start.plus(Duration.ofDays(15)))
        adult.policy = Policy(limit = 1)
        check(adult.prepare())
        adult.save()
        val restored = open(spirit, 15)
        check(!restored.interact("id", Route.EXPLORE))
        check(restored.deliver()!!.contains("test"))
        restored.save()
        check(open(spirit, 15).let { it.policy.limit == 1 && !it.prepare() && it.lookup("plan")!!.reminded })
    }
    data["CLOUD"] = data.getValue("SUN")
    check(runCatching { open(Spirit.CLOUD) }.isFailure)
    data["CLOUD"] = "broken"
    check(runCatching { open(Spirit.CLOUD) }.isFailure)
    println("PASS six private saves, restart, adult, quiet, reminders, dedup, deletion, corrupt data")
    val phone = mutableMapOf<String,String>()
    val pocket = PocketStore(phone::get) { id, value -> phone[id] = value }
    fun home(hour: Long) = AtHome(Spirit.WATER,Clock.fixed(start.plusSeconds(hour*3600),ZoneOffset.UTC),pocket)
    val h = home(0)
    h.tell("我有点累",false)
    check(h.words.contains("辛苦") && h.pet.notes().isEmpty())
    h.tell("喜欢水仙花",true)
    val key = h.pet.notes().single().key
    h.changeNote(key,"喜欢郁金香")
    h.tell("你记得吗",false)
    check("郁金香" in h.words && "水仙花" !in h.words)
    h.changeNote(key,null)
    check("郁金香" !in h.words && home(0).pet.notes().isEmpty())
    h.togglePause()
    check(home(0).pet.paused)
    h.visit(Visit.EXPLORE)
    check(h.pet.growth.days == 0)
    val ready = home(1)
    check(!ready.pet.paused)
    ready.visit(Visit.EXPLORE)
    ready.visit(Visit.HELLO)
    ready.visit(Visit.PAT)
    val sleep = home(11)
    sleep.visit(Visit.EXPLORE)
    check(sleep.pose == GardenArt.Pose.SLEEP && Route.values().all { sleep.pet.growth.score(it) == 1 })
    check(Visit.PAT.boardOp == 8 && Visit.HELLO.boardOp == 9)
    println("PASS consent, editing, local speech, rest, snooze and gesture mapping")
    val art = GardenArt()
    val sheet = BufferedImage(480, 200, BufferedImage.TYPE_INT_RGB)
    val fingerprints = mutableSetOf<Int>()
    for (spirit in Spirit.values()) {
        val i = spirit.ordinal
        for (route in Route.values().toList() + null) {
            for (pose in GardenArt.Pose.values()) {
                val frames = (0 until 24).map { step ->
                    val pixels = art.draw(spirit,route,pose,step)
                    check(pixels.all { it ushr 24 == 255 })
                    pixels.contentHashCode()
                }
                check(frames.distinct().size >= 8) { "$spirit $route $pose is static" }
                check(fingerprints.add(frames.hashCode())) { "$spirit $route $pose repeats" }
            }
        }
        sheet.setRGB(i%3*160,i/3*100,160,100,art.draw(spirit,null,GardenArt.Pose.IDLE),0,160)
    }
    if (args.isNotEmpty()) {
        val scaled = BufferedImage(960,400,BufferedImage.TYPE_INT_RGB)
        scaled.createGraphics().apply { drawImage(sheet,0,0,960,400,null); dispose() }
        ImageIO.write(scaled, "png", File(args.single()))
    }
    println("PASS ${fingerprints.size} different 24-frame sequences")
}
