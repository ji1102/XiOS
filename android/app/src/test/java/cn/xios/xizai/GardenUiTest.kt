package cn.xios.xizai

import android.animation.ValueAnimator
import android.app.AlertDialog
import android.bluetooth.*
import android.content.Intent
import cn.xios.xizai.companion.Spirit
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.TimeZone
import java.util.UUID
import android.view.View
import android.view.ViewGroup
import android.widget.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowBluetoothGatt
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowLooper
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE, qualifiers = "w360dp-h780dp")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class GardenUiTest {
    private fun visible(v: View): List<View> {
        if (v.visibility != View.VISIBLE) return emptyList()
        if (v !is ViewGroup) return listOf(v)
        return listOf(v) + (0 until v.childCount).flatMap { visible(v.getChildAt(it)) }
    }
    private fun views(a: MainActivity) = visible(a.findViewById(android.R.id.content))
    private fun text(a: MainActivity, s: String) =
        views(a).filterIsInstance<TextView>().any { s in it.text.toString() }

    private fun tap(a: MainActivity, label: String) {
        val control = views(a).first { (it is TextView && it.text.toString() == label) || it.contentDescription == label }
        check(control.isEnabled && control.performClick())
    }

    private fun artOf(view: GardenView) = GardenView::class.java.getDeclaredField("art").let {
        it.isAccessible = true
        it.get(view) as GardenArt
    }

    private fun setLocalHour(hour: Int) {
        val offset = Math.floorMod(hour - LocalTime.now(ZoneOffset.UTC).hour + 12, 24) - 12
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.ofHours(offset)))
    }

    private fun clockEvent(a: MainActivity, action: String) {
        a.sendBroadcast(Intent(action))
        ShadowLooper.idleMainLooper()
    }

    @Test fun daylightUpdatesStaticPreviewsAndFrozenActionWithoutReplayingIt() {
        val zone = TimeZone.getDefault()
        val scale = ValueAnimator.getDurationScale()
        val setScale = ValueAnimator::class.java.getDeclaredMethod("setDurationScale", Float::class.javaPrimitiveType)
        try {
            setScale.invoke(null, 0f)
            check(!ValueAnimator.areAnimatorsEnabled())
            setLocalHour(12)
            val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
            val a = ctrl.get()
            val previews = views(a).filterIsInstance<GardenView>().map(::artOf)
            val noon = previews.map { it.pixels.clone() }
            setLocalHour(0)
            clockEvent(a, Intent.ACTION_TIMEZONE_CHANGED)
            check(previews.size == 6 && previews.indices.all { !previews[it].pixels.contentEquals(noon[it]) })
            tap(a,"选择阳光  ·  熹仔")
            tap(a,"小动作")
            shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(3)
            ShadowLooper.idleMainLooper()
            val live = artOf(views(a).filterIsInstance<GardenView>().single())
            fun checkFrozen() {
                val expected = GardenArt().draw(Spirit.SUN,null,GardenArt.Pose.PEEK,11,Daylight.localSecond()/60)
                check(live.pixels.contentEquals(expected) && text(a,"相伴 0 天"))
            }
            checkFrozen()
            setLocalHour(12)
            clockEvent(a, Intent.ACTION_TIME_TICK)
            checkFrozen()
            ctrl.pause()
            setLocalHour(0)
            ctrl.resume()
            checkFrozen()
            tap(a,"换精灵")
            setLocalHour(12)
            clockEvent(a, Intent.ACTION_TIME_CHANGED)
            check(previews.indices.all { previews[it].pixels.contentEquals(noon[it]) })
            ctrl.pause().stop().destroy()
        } finally {
            TimeZone.setDefault(zone)
            setScale.invoke(null, scale)
        }
    }

    @Test fun livePetStopsWhenHiddenAndManualTricksAreFree() {
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctrl.get()
        tap(a,"选择阳光  ·  熹仔")
        ShadowLooper.idleMainLooper()
        val view = views(a).filterIsInstance<GardenView>().single()
        val art = artOf(view)
        fun frames() = List(12) {
            ShadowLooper.idleMainLooper(125,TimeUnit.MILLISECONDS)
            art.pixels.contentHashCode()
        }.distinct().size
        check(frames() > 2) { "home is still" }
        tap(a,"小动作")
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        check(shadowOf(dialog).items.map { it.toString() } == Protocol.ACTION_NAMES.toList())
        shadowOf(dialog).clickOnItem(3)
        ShadowLooper.idleMainLooper()
        check(frames() > 3 && text(a,"相伴 0 天"))
        tap(a,"工具")
        ShadowLooper.idleMainLooper()
        check(frames() == 1) { "hidden home kept drawing" }
        tap(a,"家园")
        check(frames() > 2) { "home did not resume" }
        ctrl.pause()
        check(frames() == 1) { "paused activity kept drawing" }
        ctrl.resume()
        check(frames() > 2)
        tap(a,"换精灵")
        check(frames() == 1) { "picker kept drawing" }
        tap(a,"选择水  ·  汐汐")
        check(frames() > 2)
        ctrl.pause().stop().destroy()
    }

    @Test fun pocketTools() {
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctrl.get()
        tap(a,"工具")
        tap(a,"答案之书")
        check(text(a,"本轮 1/200"))
        tap(a,"答案之书")
        check(text(a,"本轮 2/200"))
        tap(a,"掷骰子")
        shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(5)
        ShadowLooper.idleMainLooper()
        check(text(a,"6 颗骰子"))
        tap(a,"随机数字")
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        val fields = visible(dialog.window!!.decorView).filterIsInstance<EditText>()
        fields[0].setText("3")
        fields[1].setText("1")
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        check(dialog.isShowing && fields[1].error != null)
        fields[0].setText("-2")
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        check(text(a,"-2 至 1"))
        ctrl.pause().stop().destroy()
        val again = Robolectric.buildActivity(MainActivity::class.java).setup()
        tap(again.get(),"工具")
        tap(again.get(),"答案之书")
        check(text(again.get(),"本轮 3/200"))
        again.pause().stop().destroy()
    }

    private fun labels(dialog: AlertDialog) =
        visible(dialog.window!!.decorView).filterIsInstance<TextView>().map { it.text.toString() }

    @Test @Config(qualifiers = "w320dp-h640dp")
    fun fourFolkToolsAndSixSteps() {
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctrl.get()
        tap(a,"选择风  ·  飒飒")
        tap(a,"工具")
        fun open(label: String): AlertDialog {
            tap(a,label)
            ShadowLooper.idleMainLooper()
            return ShadowAlertDialog.getLatestAlertDialog().also { check(it.isShowing) }
        }
        fun AlertDialog.next() {
            getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            ShadowLooper.idleMainLooper()
        }
        fun AlertDialog.closeSheet() {
            getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
            ShadowLooper.idleMainLooper()
            check(!isShowing)
        }
        val lots = open("随缘抽签")
        val before = labels(lots)
        check(before.any { "飒飒" in it })
        lots.next()
        check(before != labels(lots))
        lots.closeSheet()
        val day = open("今日宜忌")
        val tips = labels(day)
        check("宜" in tips && "忌" in tips && day.getButton(AlertDialog.BUTTON_POSITIVE).visibility == View.GONE)
        day.closeSheet()
        val same = open("今日宜忌")
        check(labels(same) == tips)
        same.closeSheet()
        val blocks = open("圣杯占卜")
        repeat(4) {
            val words = labels(blocks)
            check(words.count { it == "阳" || it == "阴" } == 2)
            check(Cup.values().single { it.title in words }.pair in words)
            blocks.next()
        }
        blocks.closeSheet()
        val first = open("六爻起卦")
        repeat(2) { first.next() }
        check(labels(first).any { "2 / 6" in it })
        first.closeSheet()
        val resumed = open("六爻起卦")
        check(labels(resumed).any { "2 / 6" in it })
        repeat(4) { resumed.next() }
        val result = labels(resumed)
        check(result.any { it.startsWith("本卦 ·") } && result.any { "6 / 6" in it })
        check(result.any { it.startsWith("变卦 ·") || "无变卦" in it })
        resumed.next()
        check("默想一件事" in labels(resumed))
        resumed.closeSheet()
        tap(a,"家园")
        check(text(a,"相伴 0 天"))
        ctrl.pause().stop().destroy()
    }

    @Test fun lunarCalendarHasStableDayBoundaries() {
        val first = LunarDay(java.time.LocalDate.of(2024,2,10))
        val eve = LunarDay(first.date.minusDays(1))
        check(first.year == 2024 && first.month == 1 && first.day == 1 && "正月初一" in first.label)
        check(eve.year == 2023 && eve.month == 12 && "腊月" in eve.label)
        val leap = LunarDay(java.time.LocalDate.of(2025,7,25))
        check(leap.leap && "闰六月初一" in leap.label)
    }

    @Test fun adoptionInteractionMemoryAndRestart() {
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctrl.get()
        check(views(a).filterIsInstance<GardenView>().size == 6)
        tap(a,"选择芽  ·  芽兜")
        check(text(a,"芽兜") && !text(a,"开始专注"))
        tap(a,"摸摸头")
        tap(a,"打招呼")
        check(text(a,"相伴 1 天"))
        tap(a,"和我聊聊")
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        val form = visible(dialog.window!!.decorView)
        form.filterIsInstance<EditText>().single().setText("喜欢桂花")
        form.filterIsInstance<CheckBox>().single().isChecked = true
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        tap(a,"手记")
        check(text(a,"喜欢桂花") && text(a,"亲密   1") && text(a,"陪伴   1"))
        tap(a,"家园")
        tap(a,"换精灵")
        tap(a,"选择风  ·  飒飒")
        tap(a,"手记")
        check(!text(a,"喜欢桂花") && text(a,"相伴 0 天"))
        tap(a,"家园")
        tap(a,"换精灵")
        tap(a,"选择芽  ·  芽兜")
        ctrl.pause().stop().destroy()
        val second = Robolectric.buildActivity(MainActivity::class.java).setup()
        val b = second.get()
        check(text(b,"芽兜") && text(b,"相伴 1 天"))
        tap(b,"手记")
        check(text(b,"喜欢桂花"))
        tap(b,"忘掉")
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        ShadowLooper.idleMainLooper()
        check(!text(b,"喜欢桂花"))
        second.pause().stop().destroy()
        val third = Robolectric.buildActivity(MainActivity::class.java).setup()
        tap(third.get(),"手记")
        check(!text(third.get(),"喜欢桂花") && text(third.get(),"相伴 1 天"))
        third.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w320dp-h640dp")
    fun optionalBoardAndTools() {
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctrl.get()
        tap(a,"选择阳光  ·  熹仔")
        val content = a.findViewById<View>(android.R.id.content)
        val width = a.resources.displayMetrics.widthPixels
        val height = a.resources.displayMetrics.heightPixels
        content.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY))
        content.layout(0,0,width,height)
        check(views(a).filterIsInstance<GardenView>().single().height > 0)
        for (title in listOf("摸摸头","打招呼")) {
            val button = views(a).filterIsInstance<Button>().single { it.text.toString() == title }
            val pos = IntArray(2)
            button.getLocationInWindow(pos)
            check(button.width > 0 && button.height > 0 && pos[1] + button.height <= height)
        }
        check(!text(a,"每日专注目标"))
        a.onConnState(XizaiLink.ConnState.CONNECTED,"")
        a.onState(Protocol.XizaiState(0,false,false,1500,1,99,2000,25,5,90,5))
        a.onGarden(false,null)
        check(text(a,"当前固件未支持花园") && text(a,"相伴 0 天") && !text(a,"亲密度"))
        a.onGarden(true,Protocol.Garden(Protocol.Cue.ASK_PAT,2,1,6,1,0))
        check(text(a,"亲密度 6") && text(a,"花朵 1/5") && text(a,"想被摸摸头"))
        a.onGarden(true,null)
        check(!text(a,"花朵 1/5"))
        tap(a,"工具")
        check(text(a,"当前固件未支持工具显示"))
        a.onConnState(XizaiLink.ConnState.DISCONNECTED,"")
        check(text(a,"手机可离线使用"))
        check(!text(a,"花园同步"))
        tap(a,"工具")
        check(text(a,"每日专注目标") && text(a,"开始专注"))
        tap(a,"掷硬币")
        check(text(a,"硬币落地"))
        tap(a,"设备")
        check(text(a,"扫描 XIZAI") && !text(a,"每日专注目标"))
        ctrl.pause().stop().destroy()
    }

    // Robolectric 4.16.1 提供读回调模拟，需要把 Android 的读取入口接进来。
    @Implements(BluetoothGatt::class)
    class ReadingGatt : ShadowBluetoothGatt() {
        @Implementation
        protected fun readCharacteristic(c: BluetoothGattCharacteristic) = readIncomingCharacteristic(c)

        lateinit var connection: BluetoothGatt
        val frames = mutableListOf<ByteArray>()
        var reject: (ByteArray) -> Boolean = { false }

        @Suppress("DEPRECATION")
        override fun writeIncomingCharacteristic(c: BluetoothGattCharacteristic): Boolean {
            val bytes = c.value
            if (c.uuid.toString() == Protocol.CHAR_TOOL_UUID && bytes[0].toInt() == 2) {
                frames.add(bytes.clone())
                if (reject(bytes)) {
                    check(frames.size <= 2) { "repeated rejected mirror frames" }
                    gattCallback.onCharacteristicWrite(connection, c, 0x82)
                    return true
                }
            }
            return super.writeIncomingCharacteristic(c)
        }
    }

    private data class Board(val link: XizaiLink, val gatt: BluetoothGatt, val radio: ReadingGatt,
                             val state: BluetoothGattCharacteristic, val display: BluetoothGattCharacteristic)

    @Suppress("DEPRECATION")
    private fun connect(a: MainActivity, reject: (ByteArray) -> Boolean = { false }): Board {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        shadowOf(adapter).setEnabled(true)
        val address = "02:00:00:00:00:03"
        val link = MainActivity::class.java.getDeclaredField("link").let {
            it.isAccessible = true
            it.get(a) as XizaiLink
        }
        link.connect(address,"XIZAI-0003")
        val gatt = XizaiLink::class.java.getDeclaredField("gatt").let {
            it.isAccessible = true
            it.get(link) as BluetoothGatt
        }
        val service = BluetoothGattService(UUID.fromString(Protocol.SERVICE_UUID),0)
        fun characteristic(id: String, property: Int) =
            BluetoothGattCharacteristic(UUID.fromString(id),property,0).also { service.addCharacteristic(it) }
        val state = characteristic(Protocol.CHAR_STATUS_UUID,BluetoothGattCharacteristic.PROPERTY_READ)
        val bytes = byteArrayOf(1,0,0,0,7,0,0,0,0,0,0,0,0,0,0,0,25,5,80,0)
        state.value = bytes
        characteristic(Protocol.CHAR_CMD_UUID,BluetoothGattCharacteristic.PROPERTY_WRITE)
        val display = characteristic(Protocol.CHAR_TOOL_UUID,BluetoothGattCharacteristic.PROPERTY_WRITE)
        val radio = shadowOf(gatt) as ReadingGatt
        radio.connection = gatt
        radio.reject = reject
        radio.addDiscoverableService(service)
        radio.notifyConnection(address)
        ShadowLooper.idleMainLooper()
        return Board(link,gatt,radio,state,display)
    }

    private fun checkTime(frame: ByteArray) {
        check(frame.size == 16 && frame[0].toInt() == 2)
        val minute = (frame[11].toInt() and 255) + (frame[12].toInt() shl 8) - 1
        check(minute in 0..1439 && frame[13].toInt() in 0..59)
        check(frame[14].toInt() == 0 && frame[15].toInt() == 0)
        check(Math.floorMod(Daylight.localSecond() - (minute * 60 + frame[13]), 86400) <= 1)
    }

    @Suppress("DEPRECATION")
    @Config(shadows = [ReadingGatt::class])
    @Test fun connectedToolsWriteOnlyTheShownOutcome() {
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctrl.get()
        tap(a,"选择阳光  ·  熹仔")
        tap(a,"工具")
        val (link,gatt,radio,state,display) = connect(a)
        val bytes = state.value
        check(text(a,"方屏同步已开启"))
        check(link.mirroring && display.value[0].toInt() == 2 && display.value[1].toInt() == 0)
        checkTime(radio.frames.single())
        link.reconnectSaved()
        ShadowLooper.idleMainLooper()
        check(!radio.isClosed && link.mirroring)
        tap(a,"家园")
        tap(a,"换精灵")
        tap(a,"选择水  ·  汐汐")
        ShadowLooper.idleMainLooper()
        check(display.value[1].toInt() == 3 && text(a,"方屏已跟随手机"))
        tap(a,"摸摸头")
        ShadowLooper.idleMainLooper()
        val petFrame = display.value
        checkTime(petFrame)
        check(petFrame[0].toInt() == 2 && petFrame[1].toInt() == 3)
        check(petFrame[4].toInt() == 1 && petFrame[8].toInt() == 1 && petFrame[9].toInt() == 1)
        check(text(a,"亲密 1") && text(a,"花朵 1/5"))
        tap(a,"工具")
        tap(a,"掷硬币")
        val expected = ToolResult.coin(text(a,"正面朝上")).encode(7)
        check(display.value.contentEquals(expected))
        // 模拟第一次写回调还在主线程排队时连续翻两页。
        tap(a,"答案之书")
        tap(a,"答案之书")
        ShadowLooper.idleMainLooper()
        val page = pagesOfAnswers.indices.single { text(a,pagesOfAnswers[it]) && text(a,"第 ${it+1} 页") }
        val latest = ToolResult.page(page).encode(7)
        check(display.value.contentEquals(latest))
        radio.gattCallback.onCharacteristicRead(gatt,state,bytes.clone().apply { this[1] = 1 },0)
        ShadowLooper.idleMainLooper()
        check(text(a,"方屏正在计时"))
        tap(a,"答案之书")
        ShadowLooper.idleMainLooper()
        check(radio.latestWrittenBytes.contentEquals(latest))
        ctrl.pause().stop().destroy()
    }

    @Suppress("DEPRECATION")
    @Config(shadows = [ReadingGatt::class])
    @Test fun clockSyncIsQuietAndWaitsForActionsAndTimers() {
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctrl.get()
        tap(a,"选择阳光  ·  熹仔")
        val (link,_,radio,state) = connect(a)
        val frames = radio.frames
        checkTime(frames.single())
        ShadowLooper.idleMainLooper(1,TimeUnit.SECONDS)
        clockEvent(a, Intent.ACTION_TIME_TICK)
        check(frames.size == 1)
        tap(a,"摸摸头")
        tap(a,"工具")
        ShadowLooper.idleMainLooper()
        val action = frames.last()
        check(action[9].toInt() == GardenArt.Pose.PAT.ordinal && action[10].toInt() == 1)
        clockEvent(a, Intent.ACTION_TIME_CHANGED)
        check(frames.last() === action)
        ShadowLooper.idleMainLooper(4,TimeUnit.SECONDS)
        check(frames.size == 3 && frames.last()[10].toInt() == 0)
        checkTime(frames.last())
        ctrl.pause().resume()
        ShadowLooper.idleMainLooper()
        check(frames.size == 4 && frames.last()[10].toInt() == 0)
        clockEvent(a, Intent.ACTION_TIMEZONE_CHANGED)
        check(frames.size == 5 && frames.last()[10].toInt() == 0)
        checkTime(frames.last())
        fun phase(value: Int) {
            state.value = state.value.clone().apply { this[1] = value.toByte() }
            link.reconnectSaved()
            ShadowLooper.idleMainLooper()
        }
        phase(1)
        clockEvent(a, Intent.ACTION_TIME_CHANGED)
        ctrl.pause().resume()
        ShadowLooper.idleMainLooper()
        check(frames.size == 5)
        phase(0)
        check(frames.size == 6 && frames.last()[10].toInt() == 0)
        checkTime(frames.last())
        ctrl.pause().stop().destroy()
    }

    @Suppress("DEPRECATION")
    @Config(shadows = [ReadingGatt::class])
    @Test fun legacyFallbackLastsOneConnectionAndKeepsToolsWorking() {
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctrl.get()
        tap(a,"选择阳光  ·  熹仔")
        fun timed(frame: ByteArray) = (11..15).any { frame[it].toInt() != 0 }
        val old = connect(a, ::timed)
        val frames = old.radio.frames
        check(old.link.mirroring && old.link.legacyMirror && frames.size == 2)
        checkTime(frames.first())
        check(frames.last().contentEquals(frames.first().clone().apply { fill(0,11) }))
        tap(a,"摸摸头")
        ShadowLooper.idleMainLooper()
        check(frames.size == 3 && !timed(frames.last()) && frames.last()[10].toInt() == 1)
        tap(a,"设备")
        check(text(a,"更新方屏固件后可同步昼夜"))
        clockEvent(a, Intent.ACTION_TIME_CHANGED)
        ShadowLooper.idleMainLooper(4,TimeUnit.SECONDS)
        check(frames.size == 3)

        old.link.disconnect(false)
        val upgraded = connect(a)
        checkTime(upgraded.radio.frames.single())
        check(upgraded.link.mirroring && !upgraded.link.legacyMirror)

        upgraded.link.disconnect(false)
        val toolsOnly = connect(a) { true }
        check(!toolsOnly.link.mirroring && toolsOnly.link.rejectedMirror)
        check(text(a,"更新方屏固件后可跟随手机精灵和昼夜"))
        tap(a,"家园")
        tap(a,"打招呼")
        ShadowLooper.idleMainLooper()
        check(toolsOnly.radio.frames.size == 2)
        tap(a,"工具")
        tap(a,"掷硬币")
        ShadowLooper.idleMainLooper()
        check(toolsOnly.display.value.contentEquals(ToolResult.coin(text(a,"正面朝上")).encode(7)))
        ctrl.pause().stop().destroy()
    }

    @Test fun upgradeLeavesOldPairingPreferencesAndDiaryIntact() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("xizai_prefs",0)
        val address = "02:00:00:00:00:01"
        prefs.edit().putString("last_addr",address).putString("last_name","XIZAI-0001")
            .putInt("daily_goal",7).putBoolean("history_separated",true).commit()
        val diary = app.getSharedPreferences("focus_020000000001",0)
        val date = java.time.LocalDate.now()
        diary.edit().putLong("rounds_$date",2).putLong("minutes_$date",50).commit()
        val original = prefs.all.toMap()
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctrl.get()
        tap(a,"选择云  ·  绵绵")
        tap(a,"摸摸头")
        tap(a,"工具")
        check(text(a,"每天 7 轮") && text(a,"2 轮 · 50 分钟"))
        tap(a,"设备")
        check(text(a,"XIZAI-0001"))
        ctrl.pause().stop().destroy()
        check(prefs.all == original && diary.getLong("minutes_$date",0) == 50L)
    }
}
