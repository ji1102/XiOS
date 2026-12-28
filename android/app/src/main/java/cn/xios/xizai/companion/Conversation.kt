package cn.xios.xizai.companion

import java.io.Serializable
import java.time.Duration
import java.time.Instant
import java.time.LocalTime

enum class Kind { CHAT, PROFILE, HABIT, EXPERIENCE, PLAN }
enum class Source { OWNER, INFERENCE, STORY }

data class Memory(
    val key: String, val kind: Kind, val text: String, val at: Instant,
    val source: Source, val confirmed: Boolean, val expires: Instant?,
    val due: Instant?, val reminded: Boolean = false, val resolved: Boolean = false
) : Serializable {
    fun usable(now: Instant) = source == Source.OWNER && confirmed && !resolved &&
        (expires == null || now < expires) && !reminded &&
        (due == null || (now >= due && now < due.plus(Duration.ofDays(1))))
}

data class Policy(
    val limit: Int = 3, val cooldown: Duration = Duration.ofHours(2),
    val start: LocalTime = LocalTime.of(21, 0), val end: LocalTime = LocalTime.of(8, 0)
) : Serializable {
    init { require(limit >= 0 && !cooldown.isNegative) }
    fun quiet(t: LocalTime) = if (start < end) t >= start && t < end else t >= start || t < end
}

// 模型只选择本地已审定的表达，不解析任意命令或自由文本。
data class Prompt(val spirit: Spirit, val feeling: Feeling, val recent: List<String>, val topic: String?)
fun interface Expression { fun suggest(prompt: Prompt): String? }
object Preset : Expression { override fun suggest(prompt: Prompt) = "gentle" }
object MockModel : Expression {
    override fun suggest(prompt: Prompt) = if (prompt.feeling.mood >= 60) "bright" else "gentle"
}

internal fun render(prompt: Prompt, model: Expression): String {
    val style = try { model.suggest(prompt) } catch (_: Exception) { null }
    val question = if (style == "bright") "想和我分享一下吗？" else "愿意聊聊吗？"
    return prompt.spirit.line + (prompt.topic?.let { "关于「$it」，" } ?: "") + question
}
