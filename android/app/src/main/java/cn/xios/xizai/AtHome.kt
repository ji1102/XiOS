package cn.xios.xizai

import cn.xios.xizai.GardenArt.Pose
import cn.xios.xizai.companion.*
import java.time.*
import java.util.UUID

val Spirit.element get() = when (this) {
    Spirit.SUN -> "阳光"
    Spirit.WIND -> "风"
    Spirit.CLOUD -> "云"
    Spirit.WATER -> "水"
    Spirit.BUD -> "芽"
    Spirit.MOUNTAIN -> "山"
}
val Route.title get() = when (this) {
    Route.CLOSE -> "亲密"
    Route.COMPANY -> "陪伴"
    Route.EXPLORE -> "探索"
}
val Stage.title get() = when (this) {
    Stage.NEWBORN -> "初生"
    Stage.CHILD -> "幼年"
    Stage.LEANING -> "成长期"
    Stage.CHOOSING -> "可进化"
    Stage.ADULT -> "成年"
}

enum class Visit(val route: Route, val pose: Pose, val boardOp: Int? = null) {
    PAT(Route.CLOSE, Pose.PAT, 8), HELLO(Route.COMPANY, Pose.WAVE, 9),
    STAY(Route.COMPANY, Pose.STAY), EXPLORE(Route.EXPLORE, Pose.FIND)
}

/** 单写入者。只有明确的手机动作会增加成长，方屏回读与重连不走此入口。 */
class AtHome(spirit: Spirit, private val clock: Clock, store: Store) {
    val pet = Pet(spirit.name, spirit, clock, clock.millis(), store)
    var pose = Pose.IDLE
        private set
    var words = spirit.line
        private set

    init { restPose() }
    private fun restPose() {
        pose = if (pet.resting) Pose.SLEEP else Pose.IDLE
        words = when {
            pet.resting -> "我先睡啦，晚安。"
            pet.paused -> "安心忙吧，我在这里等你。"
            else -> pet.spirit.line
        }
    }

    fun checkIn() {
        pet.recover()
        if (pet.resting || pet.paused) {
            restPose()
        } else {
            if (pose == Pose.SLEEP) restPose()
            pose = Pose.IDLE
            pet.prepare()
            pet.deliver()?.let {
                words = it
                pose = Pose.WAVE
            }
        }
        pet.save()
    }

    fun visit(event: Visit) {
        pet.recover()
        val previous = pet.form
        val tired = pet.resting
        if ((tired || pet.wantsSpace) && event == Visit.EXPLORE) {
            words = "这次先不去啦，我想安静地歇会儿。"
            pose = if (tired) Pose.SLEEP else Pose.IDLE
        } else {
            val gained = pet.tap(event.route)
            pose = if (tired && event != Visit.PAT) Pose.STAY else event.pose
            words = when {
                previous != pet.form -> "长大啦！我现在是「${pet.form}」。"
                tired -> "听见你啦，梦里也有你。"
                event == Visit.PAT -> listOf("手心暖暖的！", "再靠近一点，好舒服。", "嘿，头顶有点痒。").random()
                event == Visit.HELLO -> pet.spirit.line + " 见到你真好。"
                event == Visit.STAY -> "不用说话也好，一起坐一会儿。"
                else -> listOf("小木屋的窗边有颗星！", "听，松树在给月亮唱歌。", "找到一枚松果，送给你。").random()
            }
            if (!gained && !tired) words += " 今天这条路线记满啦。"
        }
        pet.save()
    }

    fun tell(text: String, remember: Boolean) {
        val message = text.trim()
        require(message.length in 1..80)
        pet.recover()
        if (remember) pet.remember(UUID.randomUUID().toString(), Kind.PROFILE, message, confirmed = true)
        words = when {
            remember -> "我记住啦，可以在手记里改掉或忘掉它。"
            "记得" in message || "记住" in message -> pet.notes().firstOrNull()?.let { "我还记得「${it.text}」。" }
                ?: "手记里还空着。下次可以勾选让我记住。"
            "累" in message || "难过" in message || "烦" in message -> "辛苦啦。要不要坐在我旁边，吹一小会儿风？"
            "晚安" in message -> "晚安，今晚的星星留给你。"
            "早" in message -> "早呀！今天想先做哪件小事？"
            "开心" in message || "高兴" in message -> "我也跟着开心起来了！哪一刻最让你高兴？"
            else -> pet.reply(message)
        }
        pose = if (pet.resting) Pose.SLEEP else Pose.WAVE
        pet.save()
    }

    fun changeNote(key: String, text: String?) {
        require(pet.lookup(key)?.kind == Kind.PROFILE)
        if (text == null) pet.forget(key)
        else {
            require(text.trim().length in 1..80)
            pet.remember(key, Kind.PROFILE, text.trim(), confirmed = true)
        }
        restPose()
        pet.save()
    }

    fun togglePause() {
        if (pet.paused) pet.revertLater() else pet.later(clock.instant().plusSeconds(3600))
        restPose()
        pet.save()
    }

    fun choose(route: Route) {
        if (pet.choose(route)) {
            words = "以后就用「${pet.form}」的样子陪你。"
            pet.save()
        }
    }
}
