package cn.xios.xizai

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.text.*
import android.view.*
import android.widget.*
import java.time.LocalDate
import java.util.*

class MainActivity : Activity(), XizaiLink.Listener {
    internal val bgColor = 0xFF11152C.toInt()
    internal val cardColor = 0xFF1D2442.toInt()
    private val fieldColor = 0xFF10152B.toInt()
    internal val btnMuted = 0xFF232B4D.toInt()
    internal val textMain = 0xFFF6F2E9.toInt()
    internal val textSub = 0xFFB5BEDC.toInt()
    internal val goldColor = 0xFFFFC77D.toInt()
    internal val mintColor = 0xFF91E7CE.toInt()
    internal val dangerColor = 0xFFF87171.toInt()

    private lateinit var link: XizaiLink
    private lateinit var prefs: SharedPreferences
    private var curState: Protocol.XizaiState? = null
    private var connState = XizaiLink.ConnState.DISCONNECTED
    private var settingsSynced = false
    private var settingsDirty = false
    private var updatingFields = false
    private var awaitingSettings: IntArray? = null

    private lateinit var statusPill: TextView
    private lateinit var toolStatus: TextView
    private lateinit var garden: GardenPages
    private lateinit var scroll: ScrollView
    private lateinit var deviceGarden: TextView
    private var selectedTab = 0
    private var foreground = false
    private var zoneOffset = TimeZone.getDefault().getOffset(System.currentTimeMillis())
    private val clockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            garden.refreshDaylight()
            // 方屏自行走时。正常跨分钟只更新手机，夏令时切换也需要给方屏校时。
            val offset = TimeZone.getDefault().getOffset(System.currentTimeMillis())
            if (intent.action != Intent.ACTION_TIME_TICK || offset != zoneOffset) syncClock()
            zoneOffset = offset
        }
    }
    private val homeTick = object : Runnable {
        override fun run() {
            if (selectedTab == 0 && hasWindowFocus()) garden.onVisible()
            scroll.postDelayed(this, 60_000)
        }
    }
    private lateinit var timerText: TextView
    private lateinit var phaseText: TextView
    private lateinit var btnStart: Button
    private lateinit var btnPause: Button
    private lateinit var btnResume: Button
    private lateinit var btnCancel: Button
    private lateinit var btnWake: Button
    private val interactBtns = mutableListOf<Button>()

    private lateinit var totalFocus: TextView
    private lateinit var homeGoal: TextView
    private lateinit var syncSummary: TextView
    private lateinit var goalText: TextView
    private lateinit var goalProgressBar: ProgressBar
    private lateinit var goalButton: Button
    private lateinit var weekText: TextView
    private lateinit var trendText: TextView
    private var diary: FocusDiary? = null
    private var goal = 4
    private var cancelDialog: AlertDialog? = null

    private lateinit var etFocus: EditText
    private lateinit var etRest: EditText
    private lateinit var etBright: EditText
    private lateinit var etScreenOff: EditText
    private lateinit var btnSaveSettings: Button
    private lateinit var btnResetSettings: Button
    private lateinit var btnScan: Button
    private lateinit var scanHint: TextView
    private var scanAfterPermission = false
    private lateinit var scanListBox: LinearLayout
    private lateinit var savedDevText: TextView

    private val pages = mutableListOf<View>()
    private val tabBtns = mutableListOf<Button>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        run { window.statusBarColor = bgColor; window.navigationBarColor = bgColor }
        prefs = getSharedPreferences("xizai_prefs", MODE_PRIVATE)
        link = XizaiLink(this, this)
        goal = prefs.getInt("daily_goal", 4).coerceIn(1, 12)
        diary = openDiary()
        if (!prefs.getBoolean("history_separated", false)) {
            diary?.importLegacy(prefs.all, LocalDate.now())
            prefs.edit().putBoolean("history_separated", true).apply()
        }
        buildUi()
        val clockFilter = IntentFilter(Intent.ACTION_TIME_TICK).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(clockReceiver, clockFilter, RECEIVER_NOT_EXPORTED)
        else registerReceiver(clockReceiver, clockFilter)
        if (hasBlePerms() && link.savedAddress() != null) link.reconnectSaved()
    }

    override fun onDestroy() {
        unregisterReceiver(clockReceiver)
        super.onDestroy()
        link.release()
    }

    override fun onStop() {
        link.stopScan("已停止扫描，请在亮屏时重试")
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        renderStats(LocalDate.now())
        garden.setActive(selectedTab == 0)
        syncClock()
        scroll.postDelayed(homeTick, 60_000)
    }

    override fun onPause() {
        foreground = false
        garden.setActive(false)
        scroll.removeCallbacks(homeTick)
        super.onPause()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bgColor) }
        root.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            val top = if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars()).top else insets.systemWindowInsetTop
            @Suppress("DEPRECATION")
            val bot = if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime()).bottom else insets.systemWindowInsetBottom
            v.setPadding(dp(18), top + dp(10), dp(18), bot + dp(10))
            insets
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(12))
        }
        header.addView(TextView(this).apply {
            text = "熹仔  ✦"; textSize = 20f; typeface = Typeface.DEFAULT_BOLD; setTextColor(textMain)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        statusPill = TextView(this).apply {
            text = "连接方屏  ›"; textSize = 13f; setTextColor(mintColor)
            setOnClickListener { selectTab(3) }
            setPadding(dp(14), dp(10), dp(14), dp(10)); background = pill(btnMuted)
        }
        header.addView(statusPill)
        root.addView(header)

        garden = GardenPages(this, ::sendTrick) { op ->
            if (connState == XizaiLink.ConnState.CONNECTED && curState?.phase == 0) sendSimple(op)
        }
        scroll = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false }
        val container = FrameLayout(this)
        pages += garden.page
        pages += garden.book
        pages += buildToolsPage()
        pages += buildDeviceSettingsPage()
        pages.forEach { container.addView(it) }
        scroll.addView(container)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val tabs = LinearLayout(this).apply { setPadding(0, dp(8), 0, 0) }
        listOf("家园", "手记", "工具", "设备").forEachIndexed { i, title ->
            val b = actionBtn(title, cardColor, textMain) { selectTab(i) }
            tabBtns += b
            tabs.addView(b, LinearLayout.LayoutParams(0, dp(48), 1f).apply { if (i > 0) leftMargin = dp(5) })
        }
        root.addView(tabs)
        setContentView(root)
        selectTab(0)
        refreshControls()
    }

    private fun buildToolsPage(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(sectionTitle("口袋工具"))
        toolStatus = TextView(this@MainActivity).apply {
            textSize = 13f
            setPadding(0,0,0,dp(10))
        }
        addView(toolStatus)
        addView(PocketTools(this@MainActivity).panel,LinearLayout.LayoutParams(-1,-2).apply {
            bottomMargin = dp(18)
        })
        addView(sectionTitle("方屏番茄钟"))
        val hero = card().apply { gravity = Gravity.CENTER_HORIZONTAL }
        phaseText = TextView(this@MainActivity).apply {
            text = if (link.savedAddress() != null && hasBlePerms()) "正在尝试重连熹仔..." else "在「设备」连接方屏后可用"
            textSize = 14f; setTextColor(textSub); gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0)
        }
        hero.addView(phaseText)
        timerText = TextView(this@MainActivity).apply {
            text = "--:--"; textSize = 46f; typeface = Typeface.MONOSPACE; setTextColor(textMain)
            gravity = Gravity.CENTER; setPadding(0, dp(2), 0, dp(8))
        }
        hero.addView(timerText)

        val row1 = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
        btnStart = actionBtn("开始专注", goldColor, bgColor) { sendSimple(1) }
        btnPause = actionBtn("暂停", btnMuted, textMain) { sendSimple(2) }
        btnResume = actionBtn("继续", goldColor, bgColor) { sendSimple(3) }
        btnCancel = actionBtn("取消", dangerColor, bgColor) {
            val original = curState ?: return@actionBtn
            val resting = original.phase == 2
            cancelDialog = AlertDialog.Builder(this@MainActivity)
                .setTitle(if (resting) "提前结束休息？" else "取消本轮专注？")
                .setMessage(if (resting) "已完成的专注记录会保留。" else "本轮不计入专注时间。")
                .setPositiveButton(if (resting) "结束休息" else "取消专注") { _, _ ->
                    // 确认框打开时可能已自动进入休息，旧操作不能取消新的计时。
                    if (curState?.rev == original.rev && curState?.phase == original.phase) {
                        link.sendCommand(Protocol.buildSimpleCmd(4, original.rev))
                    } else Toast.makeText(this@MainActivity, "计时状态已变化，请重新确认", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("返回", null)
                .setOnDismissListener { cancelDialog = null }
                .show()
        }
        btnWake = actionBtn("唤醒", mintColor, bgColor) { sendSimple(7) }
        listOf(btnStart, btnPause, btnResume, btnCancel, btnWake).forEach {
            row1.addView(it, LinearLayout.LayoutParams(0, dp(42), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        hero.addView(row1, LinearLayout.LayoutParams(-1, -2))
        homeGoal = TextView(this@MainActivity).apply {
            textSize = 13f; gravity = Gravity.CENTER; setTextColor(mintColor)
            setPadding(0, dp(12), 0, 0)
        }
        hero.addView(homeGoal)
        syncSummary = TextView(this@MainActivity).apply {
            textSize = 13f; gravity = Gravity.CENTER; setTextColor(goldColor)
            setPadding(0, dp(6), 0, 0); visibility = View.GONE
        }
        hero.addView(syncSummary)
        addView(hero)

        val daily = card().apply {
            val row = LinearLayout(this@MainActivity).apply { gravity = Gravity.CENTER_VERTICAL }
            row.addView(sectionTitle("每日专注目标"), LinearLayout.LayoutParams(0, -2, 1f))
            goalButton = actionBtn("调整目标", btnMuted, mintColor) { chooseGoal() }
            row.addView(goalButton, LinearLayout.LayoutParams(-2, dp(40)))
            addView(row)
            goalText = TextView(this@MainActivity).apply {
                textSize = 16f; setTextColor(textMain); setPadding(0, dp(8), 0, dp(8))
            }
            addView(goalText)
            goalProgressBar = ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100; progressTintList = ColorStateList.valueOf(mintColor)
                progressBackgroundTintList = ColorStateList.valueOf(btnMuted)
            }
            addView(goalProgressBar, LinearLayout.LayoutParams(-1, dp(10)))
            addView(TextView(this@MainActivity).apply {
                text = "从手机每天首次同步起统计。跨天重连时，日期不明的轮次只显示在同步小结中。"
                textSize = 12f; setTextColor(textSub); setPadding(0, dp(8), 0, 0)
            })
        }
        addView(daily, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        totalFocus = TextView(this@MainActivity).apply {
            text = "连接方屏查看累计专注"; textSize = 14f; setTextColor(textSub)
        }
        daily.addView(totalFocus)
        val c2 = card().apply {
            addView(sectionTitle("近 7 天 · 含今天"))
            weekText = TextView(this@MainActivity).apply {
                textSize = 16f; setTextColor(textMain); setPadding(0, 0, 0, dp(10))
            }
            addView(weekText)
            addView(sectionTitle("最近的专注记录"))
            trendText = TextView(this@MainActivity).apply {
                text = "暂无本机每日变化记录（完成专注后自动统计）"; textSize = 13f; setTextColor(textSub)
            }
            addView(trendText)
        }
        addView(c2, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    }

    private fun buildDeviceSettingsPage(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val cSet = card().apply {
            addView(sectionTitle("参数设置（仅待机可保存）"))
            etFocus = addNumRow(this, "专注时长", "1~90 分钟")
            etRest = addNumRow(this, "休息时长", "1~30 分钟")
            etBright = addNumRow(this, "屏幕亮度", "10~100")
            etScreenOff = addNumRow(this, "自动息屏", "0~60 分钟，0 关闭")
            val rowBtn = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
            btnSaveSettings = actionBtn("保存设置", goldColor, bgColor) {
                val rev = curState?.rev ?: return@actionBtn
                val f = etFocus.text.toString().toIntOrNull()
                val r = etRest.text.toString().toIntOrNull()
                val b = etBright.text.toString().toIntOrNull()
                val s = etScreenOff.text.toString().toIntOrNull()
                val err = Protocol.validateSettings(f, r, b, s)
                if (err != null) return@actionBtn Toast.makeText(this@MainActivity, err, Toast.LENGTH_SHORT).show()
                awaitingSettings = intArrayOf(f!!, r!!, b!!, s!!)
                link.sendCommand(Protocol.buildSettingsCmd(f, r, b, s, rev))
            }
            btnResetSettings = actionBtn("恢复设备值", btnMuted, textMain) {
                curState?.let { fillSettings(it) }
            }
            rowBtn.addView(btnSaveSettings, LinearLayout.LayoutParams(0, dp(42), 2f).apply { rightMargin = dp(6) })
            rowBtn.addView(btnResetSettings, LinearLayout.LayoutParams(0, dp(42), 1f))
            addView(rowBtn)
        }
        addView(cSet)

        val cDev = card().apply {
            addView(sectionTitle("蓝牙方屏  ·  0.2.5"))
            savedDevText = TextView(this@MainActivity).apply { textSize = 13f; setTextColor(textSub); setPadding(0, 0, 0, dp(8)) }
            addView(savedDevText)
            val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            btnScan = actionBtn("扫描 XIZAI", mintColor, bgColor) {
                if (!hasBlePerms()) {
                    scanAfterPermission = true
                    return@actionBtn requestBlePerms()
                }
                if (!link.isBluetoothOn()) return@actionBtn Toast.makeText(this@MainActivity, "请先开启手机蓝牙", Toast.LENGTH_SHORT).show()
                link.startScan()
            }
            val btnReconn = actionBtn("重连", goldColor, bgColor) {
                if (hasBlePerms()) link.reconnectSaved() else requestBlePerms()
            }
            val btnDisc = actionBtn("断开/换设备", dangerColor, bgColor) {
                settingsSynced = false; settingsDirty = false; awaitingSettings = null; curState = null
                link.disconnect(clearSaved = true)
            }
            row.addView(btnScan, LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(4) })
            row.addView(btnReconn, LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(4) })
            row.addView(btnDisc, LinearLayout.LayoutParams(0, dp(40), 1f))
            addView(row)
            scanHint = TextView(this@MainActivity).apply {
                text = "首次配对请在系统弹窗输入 C3 屏幕上的 6 位 PAIR CODE"
                textSize = 12f; setTextColor(textSub); setPadding(0, dp(8), 0, dp(4))
            }
            addView(scanHint)
            scanListBox = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            addView(scanListBox)
        }
        addView(cDev, 0, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        val display = card().apply {
            addView(sectionTitle("方屏花园"))
            deviceGarden = TextView(this@MainActivity).apply {
                text = "连接后读取方屏存档，手机成长单独保存。"
                textSize = 14f; setTextColor(textSub);setPadding(0,0,0,dp(10))
            }
            addView(deviceGarden)
            val row = LinearLayout(this@MainActivity)
            Protocol.ACTION_NAMES.forEachIndexed { idx, title ->
                val b = actionBtn(title,btnMuted,textMain) { sendTrick(idx+1) }
                b.textSize = 12f
                interactBtns += b
                row.addView(b,LinearLayout.LayoutParams(0,dp(48),1f).apply { if(idx>0) leftMargin=dp(3) })
            }
            addView(row)
        }
        addView(display,1,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(12) })
        refreshSavedLabel()
    }

    private fun addNumRow(parent: LinearLayout, label: String, hintText: String): EditText {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, 0)
        }
        row.addView(TextView(this).apply {
            text = label; textSize = 14f; setTextColor(textMain)
        }, LinearLayout.LayoutParams(dp(86), -2))
        val et = EditText(this).apply {
            hint = hintText; inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(textMain); setHintTextColor(textSub); textSize = 14f
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply { setColor(fieldColor); cornerRadius = dp(10).toFloat() }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { if (!updatingFields) settingsDirty = true }
            })
        }
        row.addView(et, LinearLayout.LayoutParams(0, -2, 1f))
        parent.addView(row)
        return et
    }

    private fun fillSettings(s: Protocol.XizaiState) {
        updatingFields = true
        etFocus.setText(s.focusMin.toString())
        etRest.setText(s.restMin.toString())
        etBright.setText(s.brightness.toString())
        etScreenOff.setText(s.screenOffMin.toString())
        updatingFields = false
        settingsSynced = true
        settingsDirty = false
        awaitingSettings = null
    }

    private fun selectTab(idx: Int) {
        selectedTab = idx
        garden.setActive(foreground && idx == 0)
        if (idx == 1) garden.showBook()
        if (idx == 2) renderStats(LocalDate.now())
        if (idx != 3 && scroll.isAttachedToWindow) {
            currentFocus?.clearFocus()
            getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(scroll.windowToken,0)
        }
        scroll.scrollTo(0,0)
        pages.forEachIndexed { i, v -> v.visibility = if (i == idx) View.VISIBLE else View.GONE }
        tabBtns.forEachIndexed { i, b ->
            b.isSelected = i == idx
            b.background = pill(if (i == idx) goldColor else bgColor)
            b.setTextColor(if (i == idx) bgColor else textSub)
        }
    }

    private fun sendTrick(action: Int) {
        val s = curState ?: return
        if (connState == XizaiLink.ConnState.CONNECTED && s.phase == 0)
            link.sendCommand(Protocol.buildActionCmd(action,s.rev))
    }

    private fun sendSimple(op: Int) {
        val rev = curState?.rev ?: return
        link.sendCommand(Protocol.buildSimpleCmd(op, rev))
    }

    override fun onScanResult(devices: List<XizaiLink.ScannedDevice>) {
        // 广播每隔约 100 ms 到达，手指按下到抬起之间不能替换按钮。
        if (devices.isEmpty()) scanListBox.removeAllViews()
        devices.forEach { d ->
            val tag = if (d.bonded) " · 已配对" else ""
            val existing = scanListBox.findViewWithTag<Button>(d.address)
            val title = if (d.rssi == null) "${d.name} · 系统已配对"
                else "${d.name}$tag (${d.rssi} dBm)"
            if (existing != null) {
                existing.text = title
            } else {
                val b = actionBtn(title, btnMuted, textMain) {
                    if (!hasBlePerms()) return@actionBtn requestBlePerms()
                    settingsSynced = false; settingsDirty = false; awaitingSettings = null
                    link.connect(d.address, d.name)
                }
                b.tag = d.address
                scanListBox.addView(b, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(6) })
            }
        }
    }

    override fun onScanState(scanning: Boolean, message: String) {
        scanHint.text = message
        btnScan.text = if (scanning) "扫描中..." else "扫描 XIZAI"
        btnScan.isEnabled = !scanning
    }

    override fun onConnState(state: XizaiLink.ConnState, message: String) {
        connState = state
        val connecting = state == XizaiLink.ConnState.CONNECTING || state == XizaiLink.ConnState.PAIRING
        btnScan.isEnabled = !connecting
        for (i in 0 until scanListBox.childCount) scanListBox.getChildAt(i).isEnabled = !connecting
        statusPill.text = when (state) {
            XizaiLink.ConnState.CONNECTED -> "方屏已连接  ›"
            XizaiLink.ConnState.CONNECTING -> "连接中"
            XizaiLink.ConnState.PAIRING -> "配对中"
            XizaiLink.ConnState.DISCONNECTED -> "连接方屏  ›"
        }
        statusPill.setTextColor(if (state == XizaiLink.ConnState.CONNECTED) bgColor else mintColor)
        statusPill.background = pill(if (state == XizaiLink.ConnState.CONNECTED) mintColor else btnMuted)
        if (state != XizaiLink.ConnState.CONNECTED) {
            cancelDialog?.dismiss()
            syncSummary.visibility = View.GONE
            curState = null
            timerText.text = "--:--"
            phaseText.text = message
            settingsDirty = false
            settingsSynced = false
            awaitingSettings = null
            if (link.savedAddress() == null) diary = null
            totalFocus.text = "连接方屏查看累计专注"
            deviceGarden.text = "连接后读取方屏存档，手机成长单独保存。"
            garden.boardStatus(null)
            renderStats(LocalDate.now())
        }
        refreshSavedLabel()
        if (state == XizaiLink.ConnState.CONNECTED) {
            diary = openDiary()
            scanListBox.removeAllViews()
        } else {
            savedDevText.append("\n$message")
        }
        refreshControls()
    }

    override fun onState(state: Protocol.XizaiState) {
        val previous = curState
        val first = previous == null
        curState = state
        if (state.phase == 0 && previous?.phase != 0) garden.snapshot?.let { mirrorPet(it.frame()) }
        timerText.text = String.format(Locale.US, "%02d:%02d", state.remainingSec / 60, state.remainingSec % 60)
        val pName = when (state.phase) { 1 -> "专注中"; 2 -> "休息中"; else -> "待机中" }
        phaseText.text = buildString {
            append(pName)
            if (state.paused) append(" · 已暂停")
            if (state.screenOff) append(" · 已息屏")
        }
        totalFocus.text = "方屏累计 ${state.rounds} 轮 · ${state.totalFocusMin} 分钟"
        recordDaily(state, first)

        val aw = awaitingSettings
        if (aw != null && state.focusMin == aw[0] && state.restMin == aw[1] && state.brightness == aw[2] && state.screenOffMin == aw[3]) {
            fillSettings(state)
            Toast.makeText(this, "设置已保存并同步", Toast.LENGTH_SHORT).show()
        } else if (!settingsSynced && !settingsDirty) {
            fillSettings(state)
        }
        refreshControls()
    }

    override fun onGarden(supported: Boolean, garden: Protocol.Garden?) {
        val phone = this.garden.snapshot
        if (link.mirroring && phone != null) {
            val cue = garden?.cue?.takeIf { it != Protocol.Cue.QUIET }?.label
            this.garden.boardStatus(if (cue == null) "方屏已跟随手机" else "方屏 · $cue")
            deviceGarden.text = "方屏跟随手机\n${phone.summary}" +
                (if (link.legacyMirror) "\n更新方屏固件后可同步昼夜。" else "") +
                (garden?.let { "\n断开后使用方屏独立存档 · 亲密度 ${it.affinity} · 花朵 ${it.flowers}/5" } ?: "")
            return
        }
        val msg = when {
            !supported -> "当前固件未支持花园，仍可使用方屏互动和计时。"
            garden == null -> "方屏花园同步中…"
            else -> "方屏 · ${garden.cue.label}   亲密度 ${garden.affinity}   花朵 ${garden.flowers}/5"
        }
        this.garden.boardStatus(msg)
        deviceGarden.text = msg + (if (garden != null)
            "\n外形 ${garden.stage}/5 · 有效摸头 ${garden.pats} 次 · 招呼 ${garden.waves} 次" else "") +
            (if (link.rejectedMirror) "\n更新方屏固件后可跟随手机精灵和昼夜。" else "")
    }

    internal fun mirrorPet(frame: ByteArray) {
        if (curState?.phase == 0) link.sendMirror(frame)
    }

    private fun syncClock() {
        if (curState?.phase == 0) garden.snapshot?.let { link.syncClock(it) }
    }

    internal fun showTool(result: ToolResult) {
        val state = curState ?: return
        if (state.phase == 0 && link.supportsTools) link.sendTool(result, state.rev)
    }

    override fun onToolError() {
        Toast.makeText(this, "这次未能在方屏显示，结果已留在手机上", Toast.LENGTH_SHORT).show()
    }

    override fun onCommandError(msg: String) {
        awaitingSettings = null
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun refreshControls() {
        val ok = connState == XizaiLink.ConnState.CONNECTED && curState != null
        val s = curState
        val idle = ok && s?.phase == 0
        toolStatus.text = when {
            !ok -> "手机可离线使用 · 连接新版方屏可同步显示"
            !link.supportsTools -> "当前固件未支持工具显示 · 仅在手机查看"
            !idle -> "方屏正在计时 · 结果仅在手机显示"
            else -> "方屏同步已开启 · 轻按板上按键可收起"
        }
        toolStatus.setTextColor(if (idle && link.supportsTools) mintColor else textSub)
        btnStart.visibility = if (!ok || s?.phase == 0) View.VISIBLE else View.GONE
        btnPause.visibility = if (ok && s!!.phase != 0 && !s.paused) View.VISIBLE else View.GONE
        btnResume.visibility = if (ok && s!!.phase != 0 && s.paused) View.VISIBLE else View.GONE
        btnCancel.visibility = if (ok && s?.phase != 0) View.VISIBLE else View.GONE
        btnWake.visibility = if (ok && s?.screenOff == true) View.VISIBLE else View.GONE
        btnStart.isEnabled = idle; btnPause.isEnabled = ok; btnResume.isEnabled = ok
        btnCancel.isEnabled = ok; btnWake.isEnabled = ok
        btnSaveSettings.isEnabled = idle; btnResetSettings.isEnabled = ok
        interactBtns.forEach { it.isEnabled = idle }
    }

    private fun openDiary(): FocusDiary? {
        val address = link.savedAddress() ?: return null
        val file = getSharedPreferences("focus_" + address.replace(":", ""), MODE_PRIVATE)
        return FocusDiary(file.all) { changes ->
            val edit = file.edit()
            for ((key, value) in changes) edit.putLong(key, value)
            edit.apply()
        }
    }

    private fun chooseGoal() {
        val choices = Array(12) { "${it + 1} 轮" }
        AlertDialog.Builder(this).setTitle("每天想完成几轮？")
            .setSingleChoiceItems(choices, goal - 1) { dialog, index ->
                goal = index + 1
                prefs.edit().putInt("daily_goal", goal).apply()
                renderStats(LocalDate.now())
                dialog.dismiss()
            }
            .setNegativeButton("返回", null).show()
    }

    private fun recordDaily(s: Protocol.XizaiState, first: Boolean) {
        val book = diary ?: return
        val day = LocalDate.now()
        val totals = FocusCount(s.rounds, s.totalFocusMin)
        if (!first && book.last?.day == day && book.last?.last == totals) return
        val update = book.sync(day, totals, first)
        val delta = update.catchUp
        val note = when {
            update.reset -> "设备累计数已回退，今天从本次同步重新统计"
            delta != null -> "上次同步后新增 ${delta.rounds} 轮 · ${delta.minutes} 分钟"
            else -> null
        }
        syncSummary.text = note
        syncSummary.visibility = if (note == null) View.GONE else View.VISIBLE
        renderStats(day)
    }

    private fun renderStats(day: LocalDate) {
        val days = diary?.days.orEmpty()
        val count = days[day] ?: FocusCount(0, 0)
        val progress = goalProgress(count.rounds, goal)
        val synced = diary?.last?.day == day
        val label = when {
            !synced -> "等待今天首次同步"
            progress.reached -> "目标已达成"
            else -> "还差 ${progress.left} 轮"
        }
        val prefix = if (curState == null && synced) "上次同步" else "今日"
        homeGoal.text = "$prefix ${count.rounds}/$goal 轮 · $label"
        goalButton.text = "每天 $goal 轮 · 调整"
        goalText.text = "${count.rounds} 轮 · ${count.minutes} 分钟\n$label"
        goalProgressBar.progress = progress.percent
        val week = weeklyTotal(days, day)
        weekText.text = "${week.rounds} 轮 · ${week.minutes} 分钟"
        val lines = days.keys.filter { it <= day && days.getValue(it).rounds > 0 }
            .sortedDescending().take(7).map {
                val item = days.getValue(it)
                "$it    ${item.rounds} 轮 · ${item.minutes} 分钟"
            }
        trendText.text = if (lines.isEmpty()) "完成专注后，这里会记录每天的变化。" else lines.joinToString("\n")
    }

    private fun refreshSavedLabel() {
        val addr = link.savedAddress()
        val name = link.savedName()
        savedDevText.text = if (addr != null) "已记住设备：${name ?: "熹仔"}" else "请选择下方设备"
    }

    private fun hasBlePerms(): Boolean = if (Build.VERSION.SDK_INT >= 31) {
        checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else {
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestBlePerms() {
        if (hasBlePerms()) return
        val perms = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        requestPermissions(perms, 100)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode == 100) {
            val scan = scanAfterPermission
            scanAfterPermission = false
            when {
                !hasBlePerms() -> scanHint.text = if (Build.VERSION.SDK_INT >= 31)
                    "请在设置 → 应用 → 熹仔 → 权限中允许附近的设备"
                    else "请在系统设置中允许位置权限，并打开定位开关"
                scan -> link.startScan()
                else -> link.reconnectSaved()
            }
        }
    }

    internal fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(14))
        background = GradientDrawable().apply { setColor(cardColor); cornerRadius = dp(16).toFloat() }
    }

    private fun pill(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(20).toFloat() }

    private fun sectionTitle(t: String) = TextView(this).apply {
        text = t; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; setTextColor(goldColor); setPadding(0, 0, 0, dp(6))
    }

    internal fun actionBtn(label: String, bg: Int, fg: Int, onClick: () -> Unit) = Button(this).apply {
        text = label; textSize = 14f; isAllCaps = false; stateListAnimator = null
        minimumWidth = 0; minWidth = 0; maxLines = 1
        setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
        setTextColor(ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf()),
            intArrayOf((fg and 0xffffff) or (110 shl 24),fg)))
        background = android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x338888aa),pill(bg),null)
        setPadding(dp(5), 0, dp(5), 0)
        setOnClickListener { onClick() }
    }

    internal fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
