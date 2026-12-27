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
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity(), XizaiLink.Listener {
    private val bgColor = 0xFF0D1123.toInt()
    private val cardColor = 0xFF171D36.toInt()
    private val fieldColor = 0xFF10152B.toInt()
    private val btnMuted = 0xFF232B4D.toInt()
    private val textMain = 0xFFF6F2E9.toInt()
    private val textSub = 0xFF9BA4C4.toInt()
    private val goldColor = 0xFFF5B971.toInt()
    private val mintColor = 0xFF5EEAD4.toInt()
    private val dangerColor = 0xFFF87171.toInt()

    private lateinit var link: XizaiLink
    private lateinit var prefs: SharedPreferences
    private var curState: Protocol.XizaiState? = null
    private var connState = XizaiLink.ConnState.DISCONNECTED
    private var settingsSynced = false
    private var settingsDirty = false
    private var updatingFields = false
    private var awaitingSettings: IntArray? = null

    private lateinit var statusPill: TextView
    private lateinit var mascot: XizaiMascotView
    private lateinit var timerText: TextView
    private lateinit var phaseText: TextView
    private lateinit var btnStart: Button
    private lateinit var btnPause: Button
    private lateinit var btnResume: Button
    private lateinit var btnCancel: Button
    private lateinit var btnWake: Button
    private val interactBtns = mutableListOf<Button>()

    private lateinit var growthSummary: TextView
    private lateinit var growthProgress: ProgressBar
    private lateinit var trendText: TextView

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
        buildUi()
        if (hasBlePerms()) link.reconnectSaved() else requestBlePerms()
    }

    override fun onDestroy() {
        super.onDestroy()
        link.release()
    }

    override fun onStop() {
        link.stopScan("已停止扫描，请在亮屏时重试")
        super.onStop()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bgColor) }
        root.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            val top = if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars()).top else insets.systemWindowInsetTop
            @Suppress("DEPRECATION")
            val bot = if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars()).bottom else insets.systemWindowInsetBottom
            v.setPadding(dp(18), top + dp(10), dp(18), bot + dp(10))
            insets
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(12))
        }
        header.addView(TextView(this).apply {
            text = "熹仔 · XIZAI"; textSize = 20f; typeface = Typeface.DEFAULT_BOLD; setTextColor(textMain)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        statusPill = TextView(this).apply {
            text = "未连接"; textSize = 12f; setTextColor(bgColor)
            setPadding(dp(10), dp(4), dp(10), dp(4)); background = pill(textSub)
        }
        header.addView(statusPill)
        root.addView(header)

        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(10)) }
        listOf("专注", "成长", "设备与设置").forEachIndexed { i, title ->
            val b = actionBtn(title, cardColor, textMain) { selectTab(i) }
            tabBtns += b
            tabs.addView(b, LinearLayout.LayoutParams(0, dp(38), 1f).apply { if (i > 0) leftMargin = dp(8) })
        }
        root.addView(tabs)

        val scroll = ScrollView(this).apply { isFillViewport = true }
        val container = FrameLayout(this)
        pages += buildHomePage()
        pages += buildGrowthPage()
        pages += buildDeviceSettingsPage()
        pages.forEach { container.addView(it) }
        scroll.addView(container)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        selectTab(if (link.savedAddress() == null) 2 else 0)
        refreshControls()
    }

    private fun buildHomePage(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val hero = card().apply { gravity = Gravity.CENTER_HORIZONTAL }
        mascot = XizaiMascotView(this@MainActivity)
        hero.addView(mascot, LinearLayout.LayoutParams(dp(136), dp(136)))
        phaseText = TextView(this@MainActivity).apply {
            text = if (link.savedAddress() != null) "正在尝试重连熹仔..." else "请先在「设备与设置」扫描绑定"
            textSize = 14f; setTextColor(textSub); gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0)
        }
        hero.addView(phaseText)
        timerText = TextView(this@MainActivity).apply {
            text = "00:00"; textSize = 46f; typeface = Typeface.MONOSPACE; setTextColor(textMain)
            gravity = Gravity.CENTER; setPadding(0, dp(2), 0, dp(8))
        }
        hero.addView(timerText)

        val row1 = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
        btnStart = actionBtn("开始专注", goldColor, bgColor) { sendSimple(1) }
        btnPause = actionBtn("暂停", btnMuted, textMain) { sendSimple(2) }
        btnResume = actionBtn("继续", goldColor, bgColor) { sendSimple(3) }
        btnCancel = actionBtn("取消", dangerColor, bgColor) {
            AlertDialog.Builder(this@MainActivity)
                .setTitle("取消当前计时？")
                .setMessage("本轮将不会计入完成光露。")
                .setPositiveButton("确定取消") { _, _ -> sendSimple(4) }
                .setNegativeButton("继续保持", null)
                .show()
        }
        btnWake = actionBtn("唤醒", mintColor, bgColor) { sendSimple(7) }
        listOf(btnStart, btnPause, btnResume, btnCancel, btnWake).forEach {
            row1.addView(it, LinearLayout.LayoutParams(0, dp(42), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        hero.addView(row1, LinearLayout.LayoutParams(-1, -2))
        addView(hero)

        val inter = card().apply {
            addView(sectionTitle("待机互动"))
            val r1 = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            val pat = actionBtn("摸摸头", goldColor, bgColor) { sendSimple(8) }
            val greet = actionBtn("打招呼", mintColor, bgColor) { sendSimple(9) }
            interactBtns += pat; interactBtns += greet
            r1.addView(pat, LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(6) })
            r1.addView(greet, LinearLayout.LayoutParams(0, dp(40), 1f))
            addView(r1)

            val r2 = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
            Protocol.ACTION_NAMES.forEachIndexed { idx, name ->
                val b = actionBtn(name, btnMuted, textMain) {
                    val rev = curState?.rev ?: return@actionBtn
                    link.sendCommand(Protocol.buildActionCmd(idx + 1, rev))
                }
                interactBtns += b
                r2.addView(b, LinearLayout.LayoutParams(0, dp(38), 1f).apply { if (idx > 0) leftMargin = dp(4) })
            }
            addView(r2)
        }
        addView(inter, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    }

    private fun buildGrowthPage(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val c1 = card().apply {
            addView(sectionTitle("成长光露"))
            growthSummary = TextView(this@MainActivity).apply {
                text = "连接熹仔后同步光露与累计专注"; textSize = 15f; setTextColor(textMain); setPadding(0, dp(4), 0, dp(10))
            }
            addView(growthSummary)
            growthProgress = ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100; progressTintList = ColorStateList.valueOf(goldColor)
                progressBackgroundTintList = ColorStateList.valueOf(btnMuted)
            }
            addView(growthProgress, LinearLayout.LayoutParams(-1, dp(10)))
            addView(TextView(this@MainActivity).apply {
                text = "级别门槛：0 · 1 · 4 · 12 · 30 轮"; textSize = 12f; setTextColor(textSub); setPadding(0, dp(8), 0, 0)
            })
        }
        addView(c1)
        val c2 = card().apply {
            addView(sectionTitle("本机每日变化"))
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
            addView(sectionTitle("蓝牙设备 · 0.1.2"))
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
        pages.forEachIndexed { i, v -> v.visibility = if (i == idx) View.VISIBLE else View.GONE }
        tabBtns.forEachIndexed { i, b ->
            b.background = pill(if (i == idx) goldColor else cardColor)
            b.setTextColor(if (i == idx) bgColor else textMain)
        }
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
            XizaiLink.ConnState.CONNECTED -> "已连接"
            XizaiLink.ConnState.CONNECTING -> "连接中"
            XizaiLink.ConnState.PAIRING -> "配对中"
            XizaiLink.ConnState.DISCONNECTED -> "未连接"
        }
        statusPill.background = pill(if (state == XizaiLink.ConnState.CONNECTED) mintColor else textSub)
        if (state != XizaiLink.ConnState.CONNECTED) {
            curState = null
            timerText.text = "--:--"
            phaseText.text = message
            settingsDirty = false
            settingsSynced = false
            awaitingSettings = null
        }
        refreshSavedLabel()
        if (state == XizaiLink.ConnState.CONNECTED) {
            scanListBox.removeAllViews()
            selectTab(0)
        } else {
            savedDevText.append("\n$message")
        }
        refreshControls()
    }

    override fun onState(state: Protocol.XizaiState) {
        curState = state
        timerText.text = String.format(Locale.US, "%02d:%02d", state.remainingSec / 60, state.remainingSec % 60)
        val pName = when (state.phase) { 1 -> "专注中"; 2 -> "休息中"; else -> "待机中" }
        phaseText.text = buildString {
            append(pName)
            if (state.paused) append(" · 已暂停")
            if (state.screenOff) append(" · 已息屏")
        }
        mascot.updateState(state.phase, state.paused, state.screenOff)

        val lv = Protocol.levelOf(state.rounds)
        val nextTxt = lv.nextTarget?.let { " / 下一级 $it" } ?: " (已满级)"
        growthSummary.text = "光露 ${state.rounds} 轮 · Lv.${lv.level} ${lv.name}$nextTxt\n累计专注 ${state.totalFocusMin} 分钟"
        growthProgress.progress = (lv.progress * 100).toInt()
        recordDaily(state)

        val aw = awaitingSettings
        if (aw != null && state.focusMin == aw[0] && state.restMin == aw[1] && state.brightness == aw[2] && state.screenOffMin == aw[3]) {
            fillSettings(state)
            Toast.makeText(this, "设置已保存并同步", Toast.LENGTH_SHORT).show()
        } else if (!settingsSynced && !settingsDirty) {
            fillSettings(state)
        }
        refreshControls()
    }

    override fun onCommandError(msg: String) {
        awaitingSettings = null
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun refreshControls() {
        val ok = connState == XizaiLink.ConnState.CONNECTED && curState != null
        val s = curState
        val idle = ok && s?.phase == 0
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

    private fun recordDaily(s: Protocol.XizaiState) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val baseRounds = prefs.getLong("base_rounds_$today", -1L)
        val baseMin = prefs.getLong("base_min_$today", -1L)
        if (baseRounds < 0 || s.rounds < baseRounds || s.totalFocusMin < baseMin) {
            prefs.edit().putLong("base_rounds_$today", s.rounds).putLong("base_min_$today", s.totalFocusMin).apply()
        } else {
            val dr = s.rounds - baseRounds
            val dm = s.totalFocusMin - baseMin
            val entry = "$today：+$dr 轮，+$dm 分钟"
            if ((dr > 0 || dm > 0) && entry != prefs.getString("log_$today", null))
                prefs.edit().putString("log_$today", entry).apply()
        }
        val lines = prefs.all.keys.filter { it.startsWith("log_") }.sortedDescending().take(7).mapNotNull { prefs.getString(it, null) }
        trendText.text = if (lines.isEmpty()) "暂无本机每日变化记录（完成专注后自动统计）" else lines.joinToString("\n")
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

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(14))
        background = GradientDrawable().apply { setColor(cardColor); cornerRadius = dp(16).toFloat() }
    }

    private fun pill(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(20).toFloat() }

    private fun sectionTitle(t: String) = TextView(this).apply {
        text = t; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; setTextColor(goldColor); setPadding(0, 0, 0, dp(6))
    }

    private fun actionBtn(label: String, bg: Int, fg: Int, onClick: () -> Unit) = Button(this).apply {
        text = label; textSize = 12f; isAllCaps = false; stateListAnimator = null
        setTextColor(fg); background = pill(bg); setPadding(dp(6), 0, dp(6), 0)
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private class XizaiMascotView(ctx: Context) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var phase = 0
        private var paused = false
        private var screenOff = false

        fun updateState(ph: Int, pa: Boolean, off: Boolean) {
            phase = ph; paused = pa; screenOff = off; invalidate()
        }

        override fun onDraw(c: Canvas) {
            val u = width / 16f
            fun px(x: Int, y: Int, w: Int, h: Int, col: Int) {
                p.color = col; c.drawRect(x * u, y * u, (x + w) * u, (y + h) * u, p)
            }
            val body = if (screenOff) 0xFF9BA4C4.toInt() else 0xFFF6F2E9.toInt()
            val sprout = if (phase == 1) 0xFF5EEAD4.toInt() else 0xFFF5B971.toInt()
            px(7, 1, 2, 2, sprout)
            px(6, 3, 4, 2, body); px(4, 5, 8, 2, body); px(3, 7, 10, 5, body); px(4, 12, 8, 1, body)
            px(5, 13, 2, 2, 0xFFE6DEC8.toInt()); px(9, 13, 2, 2, 0xFFE6DEC8.toInt())
            val eyeH = if (screenOff || paused) 1 else 2
            px(5, 8, 2, eyeH, 0xFF151828.toInt()); px(9, 8, 2, eyeH, 0xFF151828.toInt())
            if (!screenOff) {
                px(5, 8, 1, 1, 0xFFFFFFFF.toInt()); px(9, 8, 1, 1, 0xFFFFFFFF.toInt())
                px(4, 10, 1, 1, 0xFFF7A8B8.toInt()); px(11, 10, 1, 1, 0xFFF7A8B8.toInt())
            }
        }
    }
}
