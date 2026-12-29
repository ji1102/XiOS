package cn.xios.xizai

import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import cn.xios.xizai.companion.*
import java.time.Clock

/** 手机主页、独立存档与手记。只向方屏发送形象、进度、动作编号和本地日内时间。 */
internal class GardenPages(
    private val ui: MainActivity,
    private val mirrorTrick: (Int) -> Unit,
    private val mirror: (Int) -> Unit
) {
    private val prefs = ui.getSharedPreferences("companions", Context.MODE_PRIVATE)
    private val store = PocketStore({ prefs.getString(it, null) }, { id, data ->
        prefs.edit().putString(id, data).apply()
    })
    private var session: AtHome? = null
    private var choosing = false
    private var active = false
    private var nextCheck = 0L
    private val home = stack()
    private val selection = stack()
    private val previews = mutableListOf<GardenView>()
    val book = stack()
    val page = stack()
    private val board = label("", 13, ui.mintColor).apply { visibility = View.GONE }
    private val scene = GardenView(ui, live = true)
    internal var snapshot: Mirror? = null
        private set
    private val name = label("", 23, ui.textMain, true)
    private val stage = label("", 13, ui.textSub)
    private val speech = label("", 16, ui.textMain).apply {
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        setLineSpacing(dp(2).toFloat(),1f)
    }
    private val pause = button("晚点聊") {
        session?.togglePause()
        render()
    }

    private fun stack() = LinearLayout(ui).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(ui).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun dp(n: Int) = ui.dp(n)
    private fun label(title: String, size: Int, color: Int, bold: Boolean = false) = TextView(ui).apply {
        text = title; textSize = size.toFloat(); setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    private fun button(title: String, click: () -> Unit) = ui.actionBtn(title, ui.btnMuted, ui.textMain, click)
    private fun LinearLayout.line(child: View, margin: Int = 0, h: Int = -2) {
        addView(child, LinearLayout.LayoutParams(-1, if (h < 0) h else dp(h)).apply { topMargin = dp(margin) })
    }
    private fun LinearLayout.cell(child: View, gap: Int = 0, h: Int = -2) {
        addView(child, LinearLayout.LayoutParams(0, if (h < 0) h else dp(h), 1f).apply { leftMargin = dp(gap) })
    }

    init {
        scene.onMotion = { pose -> snapshot?.let { ui.mirrorPet(it.frame(pose)) } }
        val title = row()
        title.cell(stack().apply { line(name);line(stage,2) })
        title.addView(button("换精灵") { picker() }, dp(84), dp(44))
        home.line(title)
        scene.setOnClickListener { visit(Visit.PAT) }
        home.line(scene,12)
        val talk = ui.card()
        talk.line(speech)
        home.line(talk,10)
        home.line(board,6)
        val touch = row()
        touch.cell(ui.actionBtn("摸摸头",ui.goldColor,ui.bgColor) { visit(Visit.PAT) },h=50)
        touch.cell(ui.actionBtn("打招呼",ui.mintColor,ui.bgColor) { visit(Visit.HELLO) },10,50)
        home.line(touch,12)
        home.line(row().apply {
            cell(button("陪一会") { visit(Visit.STAY) },h=46)
            cell(button("去探索") { visit(Visit.EXPLORE) },8,46)
            cell(pause,8,46)
        },8)
        home.line(row().apply {
            cell(ui.actionBtn("和我聊聊",ui.cardColor,ui.mintColor) { input(null) },h=48)
            cell(button("小动作") {
                AlertDialog.Builder(ui).setTitle("想看哪个动作？")
                    .setItems(Protocol.ACTION_NAMES) { _, index ->
                        scene.play(GardenMotion.tricks[index])
                        mirrorTrick(index + 1)
                        snapshot?.let { ui.mirrorPet(it.frame(GardenMotion.tricks[index],true)) }
                    }.show()
            },8,48)
        },10)
        page.line(selection)
        page.line(home)
        val selected = Spirit.values().firstOrNull { it.name == prefs.getString("selected",null) }
        if (selected == null || !open(selected)) picker()
    }

    fun boardStatus(summary: String?) {
        if (board.text != summary) board.text = summary
        board.visibility = if (summary == null) View.GONE else View.VISIBLE
    }

    private fun picker() {
        choosing = true
        scene.setPlaying(false)
        home.visibility = View.GONE
        selection.visibility = View.VISIBLE
        if (selection.childCount != 0) return refreshDaylight()
        selection.line(label("想和谁一起长大？",22,ui.textMain,true))
        selection.line(label("每只精灵有自己的手记，随时可以换回来。",13,ui.textSub),5)
        Spirit.values().toList().chunked(2).forEach { pair ->
            selection.line(row().apply {
                pair.forEachIndexed { index, spirit ->
                    val title = "${spirit.element}  ·  ${spirit.nameZh}"
                    val tile = stack().apply {
                        val preview = GardenView(ui)
                        preview.show(spirit,null,GardenArt.Pose.IDLE)
                        previews.add(preview)
                        line(preview)
                        line(label(title,15,ui.textMain,true).apply { gravity = Gravity.CENTER },4)
                        contentDescription = "选择$title"
                        isFocusable = true
                        setOnClickListener { open(spirit) }
                    }
                    cell(tile,if (index == 0) 0 else 12)
                }
            },14)
        }
    }

    private fun open(spirit: Spirit): Boolean {
        val next = try { AtHome(spirit,Clock.systemDefaultZone(),store) }
        catch (_: Exception) {
            Toast.makeText(ui,"这份手记暂时无法读取，已保留原存档。",Toast.LENGTH_LONG).show()
            return false
        }
        session = next
        prefs.edit().putString("selected",spirit.name).apply()
        nextCheck = 0
        choosing = false
        selection.visibility = View.GONE
        home.visibility = View.VISIBLE
        onVisible()
        scene.setPlaying(active)
        return true
    }

    fun setActive(value: Boolean) {
        active = value
        if (value) refreshDaylight()
        scene.setPlaying(active && !choosing)
        if (value) onVisible()
    }

    fun refreshDaylight() {
        if (!active) return
        val minute = Daylight.localSecond() / 60
        if (choosing) previews.forEach { it.refreshDaylight(minute) }
        else scene.refreshDaylight(minute)
    }

    fun onVisible() {
        if (choosing || session == null) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now < nextCheck) return
        nextCheck = now + 300_000
        session?.checkIn()
        render()
    }

    private fun visit(event: Visit) {
        session?.visit(event) ?: return
        event.boardOp?.let(mirror)
        render(wake = true)
    }

    private fun render(wake: Boolean = false) {
        val current = session ?: return
        val pet = current.pet
        val g = pet.growth
        val currentImage = Mirror(pet.spirit,g,pet.resting)
        snapshot = currentImage
        name.text = "${pet.spirit.nameZh}  ·  ${pet.spirit.element}"
        stage.text = "${g.stage.title}   /   相伴 ${g.days} 天" + (g.adult?.let { "   /   ${pet.form}" } ?: "")
        stage.append("\n" + currentImage.stats)
        speech.text = current.words
        pause.text = if (pet.paused) "继续聊" else "晚点聊"
        scene.contentDescription = "${pet.form}的花园，点一下摸摸头"
        scene.show(pet.spirit,g.adult,current.pose,pet.resting)
        ui.mirrorPet(currentImage.frame(current.pose,wake))
    }

    fun showBook() {
        book.removeAllViews()
        val current = session
        if (current == null) {
            book.line(label("先去家园选一只精灵吧。",16,ui.textMain))
            return
        }
        val pet = current.pet
        val growth = pet.growth
        book.line(label("${pet.spirit.nameZh}的手记",23,ui.textMain,true))
        val growthCard = ui.card().apply {
            line(label("相伴 ${growth.days} 天  ·  ${growth.stage.title}  ·  ${pet.form}",17,ui.goldColor,true))
            line(label("心情 ${pet.feeling.mood}     精力 ${pet.feeling.energy}     好奇 ${pet.feeling.curiosity}",14,ui.textSub),8)
            for (r in Route.values()) {
                val form = pet.spirit.forms[r.ordinal]
                val choice = growth.stage == Stage.CHOOSING && r in growth.leaders
                line(row().apply {
                    cell(label("${r.title}   ${growth.score(r)}     ·     $form",16,ui.textMain))
                    if (choice) addView(button("选这个") {
                        AlertDialog.Builder(ui).setTitle("进化成$form？").setMessage("成年外形将固定，日常相处仍能改变性格。")
                            .setPositiveButton("确定") { _,_ -> current.choose(r);render();showBook() }
                            .setNegativeButton("再想想",null).show()
                    },dp(84),dp(44))
                },12)
            }
            val tip = when (growth.stage) {
                Stage.ADULT -> "已经长大啦。以后也会慢慢学会你的习惯。"
                Stage.CHOOSING -> "几条路线很接近。可以自己选，也可以顺其自然。"
                else -> "摸头增加亲密，招呼和静坐算陪伴，出门探索增加好奇。每条路线每天最多记 3 次。相伴满 15 天，领先 2 分的路线会自动进化。"
            }
            line(label(tip,13,ui.textSub),12)
        }
        book.line(growthCard,12)
        book.line(row().apply {
            cell(label("记住的事",18,ui.textMain,true))
            addView(button("写一条") { input(null, true) },dp(84),dp(44))
        },16)
        val notes = pet.notes()
        if (notes.isEmpty()) book.line(label("只有你同意记住的事，才会留在这台手机上。",14,ui.textSub),10)
        for (note in notes) {
            book.line(ui.card().apply {
                line(label(note.text,16,ui.textMain))
                line(row().apply {
                    cell(button("修改") { input(note) }, h=44)
                    cell(ui.actionBtn("忘掉",ui.btnMuted,ui.dangerColor) {
                        AlertDialog.Builder(ui).setTitle("让${pet.spirit.nameZh}忘掉这件事？")
                            .setPositiveButton("忘掉") { _,_ -> current.changeNote(note.key,null);render();showBook() }
                            .setNegativeButton("取消",null).show()
                    },8,44)
                },10)
            },10)
        }
        val limit = pet.policy.limit
        book.line(button("家园主动问候   ·   " + if (limit == 0) "已关闭" else "每天最多 $limit 次") {
            AlertDialog.Builder(ui).setTitle("打开家园时主动问候")
                .setItems(arrayOf("关闭","每天 1 次","每天 2 次","每天 3 次")) { _, n ->
                    pet.policy = pet.policy.copy(limit = n);pet.save();showBook()
                }.show()
        },16,48)
        book.line(label("仅在家园内问候，间隔至少 2 小时。21 点到次日 8 点保持安静。",13,ui.textSub),8)
    }

    private fun input(note: Memory?, writing: Boolean = false) {
        val current = session ?: return
        val field = EditText(ui).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            hint = if (writing) "想让它记住什么？" else "我今天……"
            filters = arrayOf(InputFilter.LengthFilter(80))
            maxLines = 4
            setText(note?.text.orEmpty())
            setSelection(length())
        }
        val keep = CheckBox(ui).apply { text = "让${current.pet.spirit.nameZh}记在这台手机上" }
        val content = stack().apply {
            setPadding(dp(22),dp(8),dp(22),0)
            line(field)
            if (note == null && !writing) {
                line(keep)
                line(label("离线短句回应。未勾选时不保存这句话。",13,ui.textSub),4)
            }
        }
        val dialog = AlertDialog.Builder(ui).setTitle(if(note != null) "修改记忆" else "和${current.pet.spirit.nameZh}说句话")
            .setView(content).setNegativeButton("取消",null)
            .setPositiveButton(if (note != null || writing) "保存" else "说给它听",null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val text = field.text.toString().trim()
            if (text.isEmpty()) { field.error = "先写一句话吧"; return@setOnClickListener }
            if (note != null) current.changeNote(note.key,text) else current.tell(text,writing || keep.isChecked)
            dialog.dismiss()
            render()
            if (book.isShown) showBook()
        }
    }
}
