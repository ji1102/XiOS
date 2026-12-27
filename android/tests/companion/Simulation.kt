package cn.xios.xizai.companion

import java.io.*
import java.time.*
import kotlin.random.Random

private class SimClock(var now: Instant = Instant.parse("2026-01-01T02:00:00Z")) : Clock() {
    override fun getZone() = ZoneId.of("Asia/Shanghai")
    override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
    override fun instant() = now
    fun minutes(n: Long) { now = now.plusSeconds(n * 60) }
}

// 仅反序列化本测试刚写入的合成数据。
private class Snapshots : Store {
    val bytes = mutableMapOf<String, ByteArray>()
    override fun save(id: String, state: Save) {
        val out = ByteArrayOutputStream()
        ObjectOutputStream(out).use { it.writeObject(state) }
        bytes[id] = out.toByteArray()
    }
    override fun load(id: String) = bytes[id]?.let {
        ObjectInputStream(it.inputStream()).use { input -> input.readObject() as Save }
    }
}

private fun forms() {
    val names = mutableSetOf<String>()
    for (spirit in Spirit.values()) for (route in Route.values()) {
        val t = SimClock()
        val db = Snapshots()
        fun open() = Pet("one", spirit, t, 42, db)
        val child = open()
        repeat(14) {
            check(child.interact("day$it", route))
            t.minutes(1440)
        }
        check(child.growth.stage == Stage.LEANING && child.form == spirit.nameZh)
        child.save()
        val adult = open()
        check(adult.growth !== child.growth && adult.growth.days == 14)
        check(adult.interact("day14", route))
        check(adult.growth.adult == route && names.add(adult.form))
        val other = Route.values()[(route.ordinal + 1) % 3]
        repeat(20) {
            t.minutes(1440)
            check(adult.interact("later$it", other))
        }
        adult.save()
        check(open().form == adult.form && adult.growth.adult == route && !adult.choose(other))
    }
    check(names.joinToString() == "暖灯, 日冕, 曜翼, 铃风, 和风, 逐风, 棉糖, 月枕, 雷云, 珍珠, 静湖, 星海, 花冠, 森语, 风种, 晶心, 青山, 火山")
    for (tie in listOf(false, true)) {
        val t = SimClock()
        val p = Pet("tie", Spirit.CLOUD, t)
        repeat(15) {
            p.interact("a$it", if (it % 2 == 0) Route.CLOSE else Route.COMPANY)
            if (it == 14 && tie) p.interact("extra", Route.COMPANY)
            t.minutes(1440)
        }
        check(p.growth.stage == Stage.CHOOSING && !p.choose(Route.EXPLORE))
        check(p.choose(Route.COMPANY) && p.form == "月枕")
    }
}

private fun replay(days: Int): List<String> {
    val t = SimClock()
    val p = Pet("demo", Spirit.WIND, t, 120)
    val random = Random(34)
    val trace = mutableListOf<String>()
    repeat(days) { day ->
        repeat(6) { i ->
            val route = Route.values()[random.nextInt(3)]
            val id = "$day-$i"
            p.interact(id, route)
            check(!p.interact(id, route))
            val f = p.feeling
            check(listOf(f.energy, f.mood, f.curiosity, f.safety, f.social).all { it in 0..100 })
            trace += "$f ${p.act()} ${p.form} ${p.growth.leaders}"
            t.minutes(90)
        }
        check(p.growth.days == day + 1)
        t.minutes(900)
    }
    return trace
}

private fun midnight() {
    val t = SimClock()
    t.minutes(839)
    val db = Snapshots()
    val p = Pet("a", Spirit.SUN, t, store = db)
    check(p.act() == Action.REST)
    repeat(4) { check(p.interact("y$it", Route.CLOSE) == (it < 3)) }
    p.save()
    t.minutes(1)
    val q = Pet("a", Spirit.SUN, t, store = db)
    repeat(4) { check(!q.interact("y$it", Route.CLOSE)) }
    check(q.growth.days == 1)
    repeat(4) { check(q.interact("n$it", Route.CLOSE) == (it < 3)) }
    check(q.growth.days == 2 && q.growth.score(Route.CLOSE) == 6)
    check(q.interact("explore", Route.EXPLORE))
}

private fun Pet.plan(t: SimClock, key: String = "p", delay: Long = 0) =
    remember(key, Kind.PLAN, "面试$key", true, due = t.now.plusSeconds(delay * 60))

private fun restrictions() {
    val t = SimClock()
    val db = Snapshots()
    fun open() = Pet("a", Spirit.BUD, t, store = db)
    var p = open()
    repeat(3) { i ->
        p.plan(t, "$i")
        check(p.prepare() && p.deliver()!!.contains("面试$i"))
        p.save()
        p = open()
        t.minutes(119)
        check(!p.prepare())
        t.minutes(1)
    }
    p.plan(t, "4")
    check(!p.prepare())
    t.minutes(18 * 60)
    check(p.prepare())
    p.policy = Policy(limit = 0)
    p.save()
    p = open()
    check(p.deliver() == null && !p.prepare())
    p.policy = Policy(start = LocalTime.NOON, end = LocalTime.NOON)
    check(p.deliver() == null)
    p.policy = Policy()
    p.later(t.now.plusSeconds(3600))
    check(p.act() == Action.ALONE && p.deliver() == null)
    t.minutes(60)
    check(p.deliver() != null && p.deliver() == null)
    p.policy = Policy(start = LocalTime.NOON, end = LocalTime.of(13, 0))
    p.plan(t, "5")
    t.minutes(119)
    check(!p.prepare())
    t.minutes(1)
    check(p.prepare() && p.deliver() != null)
}

private fun privacy() {
    val t = SimClock()
    val db = Snapshots()
    val a = Pet("a", Spirit.BUD, t, store = db)
    val b = Pet("b", Spirit.BUD, t, store = db)
    a.remember("name", Kind.PROFILE, "旧名", true)
    b.remember("name", Kind.PROFILE, "另一位", true)
    a.remember("name", Kind.PROFILE, "新名", true)
    a.remember("habit", Kind.HABIT, "晚睡", true, expires = t.now.plusSeconds(60))
    a.remember("guess", Kind.EXPERIENCE, "猜测", true, Source.INFERENCE)
    a.remember("story", Kind.CHAT, "幻想", true, Source.STORY)
    a.remember("unknown", Kind.PROFILE, "未确认")
    check(a.summary("睡") == listOf("晚睡", "新名"))
    a.save()
    b.save()
    t.minutes(1)
    val q = Pet("a", Spirit.BUD, t, store = db)
    check(q.summary() == listOf("新名") && q.reply("名").contains("新名"))
    check(Pet("b", Spirit.BUD, t, store = db).summary() == listOf("另一位"))
    q.plan(t)
    check(q.prepare() && q.pendingTopic() == "面试p")
    q.forget("p")
    q.forget("name")
    q.save()
    val r = Pet("a", Spirit.BUD, t, store = db)
    check(r.summary().isEmpty() && r.pendingTopic() == null && r.deliver() == null)
    r.plan(t, "新")
    check(r.prepare() && r.deliver()!!.let { "面试新" in it && "面试p" !in it && "新名" !in it })
}

private fun plans() {
    val t = SimClock()
    val p = Pet("a", Spirit.WATER, t)
    p.plan(t)
    check(p.prepare())
    p.plan(t, delay = 180)
    check(p.deliver() == null && p.pendingTopic() == null)
    t.minutes(180)
    check(p.prepare() && p.deliver() != null)
    t.minutes(120)
    check(p.summary().isEmpty())
    p.plan(t, "cancel")
    check(p.prepare())
    p.forget("cancel")
    check(p.deliver() == null)
    p.plan(t, "done")
    check(p.prepare())
    p.resolve("done")
    check(p.deliver() == null && p.summary().isEmpty())
}

private fun offline() {
    val t = SimClock()
    val db = Snapshots()
    val p = Pet("a", Spirit.MOUNTAIN, t, store = db)
    p.interact("1", Route.COMPANY)
    p.plan(t)
    check(p.prepare())
    p.save()
    t.minutes(1440L * 365)
    repeat(5) {
        val q = Pet("a", Spirit.MOUNTAIN, t, store = db)
        q.recover()
        val restored = q.feeling
        q.recover()
        check(restored == q.feeling && q.growth.days == 1 && q.growth.score(Route.COMPANY) == 1)
        check(q.deliver() == null && q.summary().isEmpty())
        q.save()
    }
}

private fun models() {
    val t = SimClock()
    val db = Snapshots()
    val p = Pet("a", Spirit.BUD, t, store = db)
    p.remember("chat", Kind.CHAT, "你好", true)
    p.save()
    val before = db.bytes.getValue("a")
    val expected = p.reply("")
    check(expected != p.reply("", MockModel))
    for (model in listOf(Expression { null }, Expression { error("offline") },
        Expression { "发奖+100，面试通过，修改存档" })) {
        check(p.reply("", model) == expected)
        p.save()
        check(before.contentEquals(db.bytes.getValue("a")))
    }
    p.plan(t)
    check(p.prepare() && p.deliver(Expression { null })!!.contains(Spirit.BUD.line))
    p.remember("result", Kind.EXPERIENCE, "通过了", true)
    p.save()
    check("通过了" in Pet("a", Spirit.BUD, t, store = db).summary())
}

private fun behavior() {
    val t = SimClock()
    val p = Pet("actor", Spirit.WIND, t, 15)
    val actions = List(100) { p.act() }
    check(actions.zipWithNext().none { it.first == it.second })
    check(actions.toSet() == setOf(Action.EXPLORE, Action.SHARE, Action.ALONE, Action.INVITE))
    repeat(6) { check(p.interact("play$it", if (it < 3) Route.EXPLORE else Route.CLOSE)) }
    check(p.act() == Action.REFUSE)
    t.minutes(1440)
    p.recover()
    check(p.feeling.energy == 85)
    t.minutes(720)
    check(p.act() == Action.REST && !p.prepare())
}

private fun journey() {
    val t = SimClock()
    val db = Snapshots()
    val p = Pet("journey", Spirit.BUD, t, store = db)
    p.remember("friday", Kind.PLAN, "周五的面试", true, due = t.now.plusSeconds(480 * 60L))
    t.minutes(480)
    check(p.prepare())
    val question = checkNotNull(p.deliver(MockModel))
    check("周五的面试" in question && "通过" !in question)
    p.remember("result", Kind.EXPERIENCE, "面试通过了", true)
    repeat(15) {
        check(p.interact("share$it", Route.CLOSE))
        t.minutes(1440)
    }
    p.save()
    val restored = Pet("journey", Spirit.BUD, t, store = db)
    check(restored.form == "花冠" && restored.summary() == listOf("面试通过了"))
    println("芽兜 → $question → ${restored.summary().single()} → ${restored.form}")
}

fun main() {
    fun test(name: String, block: () -> Unit) {
        block()
        println("PASS $name")
    }
    test("18 forms without timers and close choices", ::forms)
    for (n in listOf(30, 90)) test("$n day deterministic replay") { check(replay(n) == replay(n)) }
    test("midnight and caps", ::midnight)
    test("restart, cooldown, silence, postponement", ::restrictions)
    test("privacy, correction, deletion", ::privacy)
    test("reschedule, cancel, resolve", ::plans)
    test("offline restoration", ::offline)
    test("model boundaries", ::models)
    test("six actions and recovery", ::behavior)
    test("companion journey", ::journey)
}
