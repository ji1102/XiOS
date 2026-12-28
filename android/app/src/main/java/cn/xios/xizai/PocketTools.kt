package cn.xios.xizai

import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import kotlin.random.Random

/** 手机抽取一次，方屏可同步显示，不写入宠物的记忆或成长。 */
internal class PocketTools(private val ui: MainActivity) {
    private val prefs = ui.getSharedPreferences("pocket_tools", Context.MODE_PRIVATE)
    private val folk = FolkDialogs(ui)
    private val book = AnswerBook(prefs.getString("deck_v1",null)) {
        prefs.edit().putString("deck_v1",it).apply()
    }
    private fun column() = LinearLayout(ui).apply { orientation = LinearLayout.VERTICAL }
    val panel = column()
    private val heading = TextView(ui).apply {
        gravity = Gravity.CENTER
        textSize = 13f
        setTextColor(ui.mintColor)
        text = "答案之书   ·   ${book.size} 页"
    }
    private val result = TextView(ui).apply {
        text = "默想一个问题，翻开答案之书。"
        textSize = 16f
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(ui.textMain)
        setPadding(0,ui.dp(7),0,0)
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val display = ui.card().apply {
        gravity = Gravity.CENTER
        minimumHeight = ui.dp(102)
        addView(heading, -1,-2)
        addView(result,-1,-2)
    }
    private var low = 1
    private var high = 100

    init {
        panel.addView(display)
        pair("答案之书",::turn,"掷硬币",::coin)
        pair("掷骰子",::chooseDice,"随机数字",::chooseRange)
        panel.addView(TextView(ui).apply {
            text = "随缘小铺"
            typeface = Typeface.DEFAULT_BOLD
            textSize = 14f
            setTextColor(ui.goldColor)
            setPadding(0,ui.dp(18),0,0)
        })
        pair("随缘抽签",folk::fortune,"今日宜忌",folk::today)
        pair("圣杯占卜",folk::blocks,"六爻起卦",folk::six)
    }
    private fun pair(a: String, left: () -> Unit, b: String, right: () -> Unit) {
        val line = LinearLayout(ui)
        line.addView(ui.actionBtn(a,ui.btnMuted,ui.goldColor,left),LinearLayout.LayoutParams(0,ui.dp(48),1f))
        line.addView(ui.actionBtn(b,ui.btnMuted,ui.mintColor,right),LinearLayout.LayoutParams(0,ui.dp(48),1f)
            .apply { leftMargin = ui.dp(8) })
        panel.addView(line,LinearLayout.LayoutParams(-1,-2).apply { topMargin = ui.dp(8) })
    }

    private fun reveal(title: String, message: String, again: () -> Unit, flip: Boolean = false) {
        heading.text = title
        result.text = message
        result.textSize = if (message.length > 13) 17f else 20f
        display.setOnClickListener { again() }
        display.isFocusable = true
        display.contentDescription = "$title。$message。轻点再来一次"
        result.animate().cancel()
        result.rotationY = 0f
        result.translationY = 0f
        if (ValueAnimator.areAnimatorsEnabled()) {
            if (flip) result.rotationY = -80f else result.translationY = ui.dp(8).toFloat()
            result.animate().rotationY(0f).translationY(0f).setDuration(280L).start()
        }
    }

    private fun turn() {
        val answer = book.turn()
        ui.showTool(ToolResult.page(book.page!!))
        reveal("第 ${book.page!! + 1} 页   ·   本轮 ${book.opened}/${book.size}",answer,::turn,true)
    }

    private fun coin() {
        val heads = Random.nextBoolean()
        val face = if (heads) "正面" else "反面"
        ui.showTool(ToolResult.coin(heads))
        reveal("掷硬币   ·   轻点再掷","硬币落地，${face}朝上。",::coin,true)
    }

    private fun dice(count: Int) {
        val values = rollDice(count)
        ui.showTool(ToolResult.dice(values))
        reveal("$count 颗骰子   ·   合计 ${values.sum()}   ·   轻点再掷",values.joinToString("   "),{ dice(count) })
    }

    private fun chooseDice() {
        AlertDialog.Builder(ui).setTitle("掷几颗骰子？")
            .setItems(Array(6) { "${it+1} 颗" }) { _, i -> dice(i+1) }
            .setNegativeButton("取消",null).show()
    }

    private fun number() {
        val value = drawNumber(low,high)
        ui.showTool(ToolResult.number(value))
        reveal("$low 至 $high   ·   轻点再抽",value.toString(),::number)
    }

    private fun chooseRange() {
        fun field(n: Int,label: String) = EditText(ui).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
            hint = label
            contentDescription = label
            setText(n.toString())
            setSelectAllOnFocus(true)
        }
        val from = field(low,"最小值")
        val to = field(high,"最大值")
        val ranges = LinearLayout(ui)
        for (end in listOf(10,100,1000)) {
            val quick = ui.actionBtn("1–$end",ui.btnMuted,ui.mintColor) {
                from.setText("1"); to.setText(end.toString())
            }
            ranges.addView(quick,LinearLayout.LayoutParams(0,ui.dp(44),1f).apply { leftMargin = ui.dp(3) })
        }
        val form = column().apply {
            setPadding(ui.dp(16),ui.dp(10),ui.dp(16),0)
            addView(ranges)
            addView(TextView(ui).apply { text = "最小值"; setPadding(0,ui.dp(12),0,0) })
            addView(from)
            addView(TextView(ui).apply { text = "最大值" })
            addView(to)
        }
        val dialog = AlertDialog.Builder(ui).setTitle("随机数字 · 包含两端")
            .setView(form).setPositiveButton("抽一个",null).setNegativeButton("取消",null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val a = from.text.toString().toIntOrNull()
            val b = to.text.toString().toIntOrNull()
            when {
                a == null -> from.error = "请填写有效整数"
                b == null -> to.error = "请填写有效整数"
                a >= b -> to.error = "最大值要大于最小值"
                else -> { low = a; high = b; number(); dialog.dismiss() }
            }
        }
    }
}
