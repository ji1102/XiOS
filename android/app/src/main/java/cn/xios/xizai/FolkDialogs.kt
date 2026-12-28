package cn.xios.xizai

import android.animation.ValueAnimator
import android.app.AlertDialog
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.icu.util.Calendar
import android.icu.util.ChineseCalendar
import android.icu.util.TimeZone
import android.view.Gravity
import android.view.View
import android.widget.*
import cn.xios.xizai.companion.Spirit
import java.time.LocalDate
import java.time.ZoneId

/** 用手机上的当天日期在中国时区正午查农历。闰月和正月以前的公历年单独处理。 */
internal class LunarDay(val date: LocalDate) {
    private val calendar = ChineseCalendar(TimeZone.getTimeZone("Asia/Shanghai")).apply {
        timeInMillis = date.atTime(12,0).atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()
    }
    val month = calendar[Calendar.MONTH] + 1
    val day = calendar[Calendar.DAY_OF_MONTH]
    val leap = calendar[Calendar.IS_LEAP_MONTH] == 1
    val year = date.year - if (date.monthValue <= 2 && month >= 11) 1 else 0
    val label: String get() {
        val stem = "甲乙丙丁戊己庚辛壬癸"[Math.floorMod(year-4,10)]
        val branch = "子丑寅卯辰巳午未申酉戌亥"[Math.floorMod(year-4,12)]
        val monthName = (if (leap) "闰" else "") + "正二三四五六七八九十冬腊"[month-1]
        val dayName = when (day) {
            10 -> "初十"
            20 -> "二十"
            30 -> "三十"
            else -> "${"初十廿"[day/10]}${"一二三四五六七八九"[day%10-1]}"
        }
        return "$stem${branch}年 · ${monthName}月$dayName"
    }
}

internal class FolkDialogs(private val ui: MainActivity) {
    private var lastLot = -1
    private val casts = mutableListOf<Cast>()
    private var castDate: LocalDate? = null
    private fun dp(n: Int) = ui.dp(n)
    private fun petName(): String {
        val id = ui.getSharedPreferences("companions",0).getString("selected",null)
        return Spirit.values().find { it.name == id }?.nameZh ?: "熹仔"
    }

    private fun label(value: String, size: Int, color: Int, strong: Boolean = false) =
        TextView(ui).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (strong) typeface = Typeface.DEFAULT_BOLD
            setLineSpacing(dp(3).toFloat(),1f)
            gravity = Gravity.CENTER
        }

    private inner class Sheet(title: String) {
        private val body = LinearLayout(ui).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16),dp(14),dp(16),dp(12))
            setBackgroundColor(ui.bgColor)
        }
        private val scroll = ScrollView(ui).apply { addView(body) }
        private val dialog = AlertDialog.Builder(ui).setTitle(title).setView(scroll)
            .setPositiveButton("再来一次",null).setNegativeButton("收好",null).show()

        fun start() {
            body.removeAllViews()
            scroll.scrollTo(0,0)
        }

        fun text(value: String, size: Int = 15, color: Int = ui.textMain, strong: Boolean = false) {
            body.addView(label(value,size,color,strong),LinearLayout.LayoutParams(-1,-2).apply {
                if (body.childCount != 0) topMargin = dp(9)
            })
        }

        fun tokens(faces: List<String>, curved: Boolean = false) {
            val row = LinearLayout(ui).apply { gravity = Gravity.CENTER }
            for ((i, face) in faces.withIndex()) {
                val light = face == "阳" || face == "正"
                val fill = if (light) ui.goldColor else ui.btnMuted
                val token = label(face,18,if (light) ui.bgColor else ui.mintColor,true).apply {
                    background = GradientDrawable().apply {
                        setColor(fill)
                        setStroke(dp(2), if (light) 0xffffdfa8.toInt() else ui.mintColor)
                        if (curved) {
                            val r = dp(44).toFloat()
                            val s = dp(7).toFloat()
                            cornerRadii = if (i == 0) floatArrayOf(r,r,s,s,s,s,r,r)
                                else floatArrayOf(s,s,r,r,r,r,s,s)
                        } else shape = GradientDrawable.OVAL
                    }
                }
                row.addView(token,LinearLayout.LayoutParams(dp(46),dp(if (curved) 62 else 46)).apply {
                    if (i > 0) leftMargin = dp(10)
                })
                if (ValueAnimator.areAnimatorsEnabled()) {
                    token.rotationX = 90f
                    token.translationY = -dp(9).toFloat()
                    token.animate().rotationX(0f).translationY(0f).setDuration(280L+i*55L).start()
                }
            }
            body.addView(row,LinearLayout.LayoutParams(-1,-2).apply { topMargin = dp(8) })
        }

        fun next(title: String?, action: () -> Unit = {}) {
            val b = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            if (title == null) b.visibility = View.GONE else {
                b.text = title
                b.setOnClickListener { action() }
            }
        }

        fun bottom(text: String = "随缘小玩意 · 仅供娱乐") {
            this.text(text,12,ui.textSub)
        }
    }

    fun fortune() {
        val sheet = Sheet("随缘抽签")
        fun shake() {
            val index = gardenLots.indices.filter { it != lastLot }.random()
            lastLot = index
            val lot = gardenLots[index]
            ui.showTool(ToolResult.lot(index))
            sheet.start()
            sheet.text("第 ${index+1} 签   ·   ${lot.level}   ·   ${lot.luck}",14,ui.mintColor)
            sheet.text(lot.title,22,ui.goldColor,true)
            sheet.text("${petName()}递给你一张小纸条",13,ui.textSub)
            sheet.text(lot.message,17)
            sheet.bottom()
        }
        shake()
        sheet.next("再抽一签",::shake)
    }

    fun today() {
        val lunar = LunarDay(LocalDate.now())
        val tips = dailyTips(lunar.year,lunar.month,lunar.day,lunar.leap)
        ui.showTool(ToolResult.day(tips))
        with(Sheet("今日宜忌")) {
            text(lunar.label,19,ui.goldColor,true)
            text(lunar.date.toString(),13,ui.textSub)
            text("宜",20,ui.mintColor,true)
            text(tips.good.joinToString("  ·  "))
            text("忌",20,ui.dangerColor,true)
            text(tips.skip.joinToString("  ·  "))
            bottom("每日趣味抽取 · 同一天结果相同")
            next(null)
        }
    }

    fun blocks() {
        val sheet = Sheet("圣杯占卜 · 掷筊")
        fun toss() {
            val result = MoonBlocks.toss()
            ui.showTool(ToolResult.cup(result))
            sheet.start()
            sheet.tokens(listOf(result.left,result.right).map { if (it) "阳" else "阴" },true)
            sheet.text(result.cup.title,23,ui.goldColor,true)
            sheet.text(result.cup.pair,14,ui.mintColor)
            sheet.text(result.cup.note,16)
            sheet.bottom()
        }
        toss()
        sheet.next("再掷一次",::toss)
    }

    fun six() {
        val sheet = Sheet("六爻起卦")
        if (castDate != LocalDate.now()) casts.clear()
        fun update() {
            sheet.start()
            val count = casts.size
            val lines = casts.map { it.line }
            val reading = if (count == 6) SixLines.resolve(lines,requireNotNull(castDate)) else null
            if (count == 0) {
                sheet.text("默想一件事",21,ui.goldColor,true)
                sheet.text("每次摇三枚钱，从初爻往上记。\n摇满六次，就能看到本卦和动爻。")
            } else {
                sheet.tokens(casts.last().coins.map { if (it) "反" else "正" })
                sheet.text("${lineNames[count-1]} · ${lines.last().title}   $count / 6",14,ui.mintColor)
            }
            if (reading != null) {
                val hex = reading.original
                sheet.text("本卦 · ${hex.name}",21,ui.goldColor,true)
                sheet.text("${hex.palace}属${hex.element}   ·   ${hex.verdict}",14,ui.mintColor)
                sheet.text(hex.meaning)
                val changed = reading.changed
                if (changed != null) {
                    val moving = lines.indices.filter { lines[it].moving }.joinToString("、") { lineNames[it] }
                    sheet.text("变卦 · ${changed.name}",18,ui.goldColor,true)
                    sheet.text("$moving 发动",13,ui.mintColor)
                    sheet.text(changed.meaning)
                } else sheet.text("六爻皆静，无变卦",14,ui.textSub)
            }
            for (i in 5 downTo 0) {
                val line = lines.getOrNull(i)
                val symbol = when (line?.yang) { true -> "━━━━━"; false -> "━━　━━"; null -> "···········" }
                val suffix = if (line?.moving == true) " 动" else ""
                sheet.text("${lineNames[i]}   $symbol   ${line?.title ?: "待摇"}$suffix",15,
                    when { line == null -> ui.textSub; line.moving -> ui.goldColor; else -> ui.textMain })
                if (reading != null) sheet.text(reading.details[i],13,ui.textSub)
            }
            sheet.bottom(if (count in 1..5) "暂时收好后可在本次使用中继续" else "民俗体验 · 仅供娱乐")
            if (count == 6) {
                sheet.next("重新起卦") { casts.clear(); ui.showTool(ToolResult.clear()); update() }
            } else {
                sheet.next("摇${lineNames[count]}") {
                    if (casts.isEmpty()) castDate = LocalDate.now()
                    casts += Cast.roll()
                    ui.showTool(ToolResult.hex(casts))
                    update()
                }
            }
        }
        update()
    }
}
