package cn.xios.xizai

import android.app.AlertDialog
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
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowLooper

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
        a.onConnState(XizaiLink.ConnState.DISCONNECTED,"")
        check(!text(a,"花园同步"))
        tap(a,"工具")
        check(text(a,"每日专注目标") && text(a,"开始专注"))
        tap(a,"掷硬币")
        check(text(a,"硬币落地"))
        tap(a,"设备")
        check(text(a,"扫描 XIZAI") && !text(a,"每日专注目标"))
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
