package cn.xios.xizai.companion

import java.io.Serializable
import java.time.*
import kotlin.random.Random

interface Store {
    fun load(id: String): Save?
    fun save(id: String, state: Save)
}

internal data class Pending(val key: String?, val created: Instant) : Serializable

class Save internal constructor(
    internal val id: String, internal val spirit: Spirit, internal var tick: Instant, internal var seed: Long
) : Serializable {
    internal val growth = Growth()
    internal var feeling = Feeling(85, 65, spirit.curiosity, 60, spirit.social)
    internal var last: Action? = null
    internal var busyUntil = Instant.MIN
    internal val memories = mutableMapOf<String, Memory>()
    internal var policy = Policy()
    internal var lastSent: Instant? = null
    internal val sent = mutableMapOf<LocalDate, Int>()
    internal var pending: Pending? = null
    internal var previousKey: String? = null
}

class Pet(
    id: String, val spirit: Spirit, private val clock: Clock, seed: Long = 1,
    private val store: Store? = null
) {
    private val s = store?.load(id) ?: Save(id, spirit, clock.instant(), seed)
    init {
        require(id.isNotBlank() && s.id == id && s.spirit == spirit)
        recover()
    }
    fun save() = store?.save(s.id, s)
    val growth get() = s.growth
    val form get() = growth.adult?.let { spirit.forms[it.ordinal] } ?: spirit.nameZh
    val feeling get() = s.feeling
    var policy: Policy
        get() = s.policy
        set(value) { s.policy = value }
    private fun local(now: Instant) = now.atZone(clock.zone)
    private fun asleep(now: Instant) = local(now).hour !in spirit.wake until 22

    // 每次只推进完整小时，保留不足一小时的余量。
    fun recover() {
        val now = clock.instant()
        val hours = Duration.between(s.tick, now).toHours()
        if (hours > 0) {
            val close = growth.score(Route.CLOSE)
            val explore = growth.score(Route.EXPLORE)
            val company = growth.score(Route.COMPANY)
            val home = Feeling(85, 65, (spirit.curiosity + explore / 3).coerceAtMost(100),
                (60 + company / 3).coerceAtMost(100), (spirit.social + close / 3 - company / 5).coerceIn(25, 100))
            s.feeling = feeling.recover(hours, home)
            s.tick = s.tick.plus(Duration.ofHours(hours))
        }
        s.pending?.let { if (now >= it.created.plus(Duration.ofDays(1))) s.pending = null }
    }

    fun interact(eventId: String, route: Route): Boolean {
        recover()
        if (!growth.record(LocalDate.now(clock), eventId, route)) return false
        s.feeling = feeling.respond(route)
        return true
    }

    fun choose(route: Route) = growth.choose(route)
    fun tap(route: Route): Boolean {
        recover()
        if (!growth.recordTap(LocalDate.now(clock), route)) return false
        s.feeling = feeling.respond(route)
        return true
    }
    val resting get() = asleep(clock.instant()) || feeling.energy < 20
    val wantsSpace get() = clock.instant() < s.busyUntil || feeling.energy < 35 || feeling.safety < 30
    fun notes() = s.memories.values.filter { it.kind == Kind.PROFILE }.reversed()
    fun revertLater() { s.busyUntil = Instant.MIN }
    val paused get() = clock.instant() < s.busyUntil

    fun act(): Action {
        recover()
        val now = clock.instant()
        val action = feeling.decide(asleep(now), now < s.busyUntil, s.last, Random(s.seed++))
        s.last = action
        return action
    }

    fun later(until: Instant) {
        require(until > clock.instant())
        s.busyUntil = until
        s.feeling = feeling.copy(social = (feeling.social - 8).coerceAtLeast(0))
    }

    // 使用同一逻辑键纠正或改期。确认表示主人已同意引用或提醒。
    fun remember(
        key: String, kind: Kind, text: String, confirmed: Boolean = false,
        source: Source = Source.OWNER, expires: Instant? = null, due: Instant? = null
    ) {
        require(key.isNotBlank() && text.isNotBlank() && (kind == Kind.PLAN) == (due != null))
        val now = clock.instant()
        require(expires == null || expires > (due ?: now))
        forget(key)
        s.memories[key] = Memory(key, kind, text, now, source, confirmed, expires, due)
        if (kind == Kind.CHAT) {
            val chats = s.memories.values.filter { it.kind == Kind.CHAT }
            if (chats.size > 20) forget(chats.first().key)
        }
    }

    fun forget(key: String) {
        if (s.pending?.key == key) s.pending = null
        if (s.previousKey == key) s.previousKey = null
        s.memories.remove(key)
    }

    fun resolve(key: String) {
        val plan = s.memories[key] ?: return
        require(plan.kind == Kind.PLAN)
        forget(key)
        s.memories[key] = plan.copy(resolved = true)
    }

    fun lookup(key: String) = s.memories[key]
    fun relevant(query: String = ""): List<Memory> {
        val now = clock.instant()
        return s.memories.values.filter { it.usable(now) }.sortedWith(
            compareByDescending<Memory> { it.kind == Kind.PLAN }
                .thenByDescending { it.text.contains(query, ignoreCase = true) }
                .thenByDescending { it.at }
        )
    }
    fun summary(query: String = "") = relevant(query).take(3).map { it.text }

    private fun allowed(now: Instant): Boolean {
        val time = local(now)
        return !asleep(now) && !policy.quiet(time.toLocalTime()) && now >= s.busyUntil &&
            (s.sent[time.toLocalDate()] ?: 0) < policy.limit &&
            (s.lastSent?.let { Duration.between(it, now) >= policy.cooldown } ?: true) &&
            feeling.energy >= 35 && feeling.social >= 20 && feeling.safety >= 30
    }

    fun prepare(query: String = ""): Boolean {
        recover()
        val now = clock.instant()
        if (!allowed(now) || s.pending != null) return false
        val topic = relevant(query).firstOrNull { it.key != s.previousKey }
        if (topic?.kind != Kind.PLAN && act() !in listOf(Action.INVITE, Action.SHARE)) return false
        s.pending = Pending(topic?.key, now)
        return true
    }

    private fun prompt(key: String?) = Prompt(spirit, feeling,
        relevant().filter { it.kind == Kind.CHAT }.take(2).map { it.text }, key?.let { lookup(it)?.text })

    fun reply(query: String, model: Expression = Preset) =
        render(prompt(relevant(query).firstOrNull()?.key), model)

    fun pendingTopic(): String? = s.pending?.key?.let { lookup(it) }?.takeIf { it.usable(clock.instant()) }?.text

    fun deliver(model: Expression = Preset): String? {
        recover()
        val pending = s.pending ?: return null
        if (!allowed(clock.instant())) return null
        val topic = pending.key?.let { lookup(it) }
        if (pending.key != null && pendingTopic() == null) {
            s.pending = null
            return null
        }
        val message = render(prompt(pending.key), model)
        val now = clock.instant()
        if (s.pending !== pending || !allowed(now) || topic?.usable(now) == false ||
            now >= pending.created.plus(Duration.ofDays(1))) return null
        val date = local(now).toLocalDate()
        s.sent[date] = (s.sent[date] ?: 0) + 1
        s.lastSent = now
        s.pending = null
        s.previousKey = pending.key
        if (topic?.kind == Kind.PLAN) s.memories[topic.key] = topic.copy(reminded = true)
        return message
    }
}
