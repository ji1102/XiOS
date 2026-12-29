package cn.xios.xizai

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.View
import cn.xios.xizai.companion.*

class GardenView(context: Context, private val live: Boolean = false) : View(context) {
    private val art = GardenArt()
    private val bitmap = Bitmap.createBitmap(art.width, art.height, Bitmap.Config.ARGB_8888)
    private val paint = Paint().apply { isFilterBitmap = false }
    private val dest = Rect()
    private val motion = GardenMotion()
    private var spirit = Spirit.SUN
    private var adult: Route? = null
    private var asleep = false
    private var visible = false
    private var elapsed = 0L
    private var resumedAt = 0L
    private val update = Runnable { tick() }
    // 只通知新动作，8 fps 动画由方屏在本地播放。
    internal var onMotion: ((GardenArt.Pose) -> Unit)? = null
    private var lastPose: GardenArt.Pose? = null
    private var lastStep = 0
    private var minuteOfDay = 0

    init {
        background = GradientDrawable().apply {
            setColor(0xff252452.toInt())
            cornerRadius = 18 * resources.displayMetrics.density
        }
        clipToOutline = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(width, resolveSize(width * art.height / art.width, heightMeasureSpec))
    }

    private fun now() = elapsed + if (visible) SystemClock.uptimeMillis() - resumedAt else 0L

    fun show(spirit: Spirit, adult: Route?, pose: GardenArt.Pose, asleep: Boolean = false) {
        this.spirit = spirit
        this.adult = adult
        this.asleep = asleep
        minuteOfDay = Daylight.localSecond() / 60
        play(pose)
    }

    fun play(pose: GardenArt.Pose) {
        removeCallbacks(update)
        lastPose = pose
        motion.start(now(),pose,asleep)
        if (live && visible && ValueAnimator.areAnimatorsEnabled()) tick()
        else paintFrame(pose, if (live) 11 else 0)
    }

    // 时间变化只重画当前帧。禁用动画和选宠缩略图也能换景，不重新播放动作。
    internal fun refreshDaylight(minute: Int) {
        if (minute == minuteOfDay) return
        minuteOfDay = minute
        lastPose?.let { paintFrame(it, lastStep) }
    }

    private fun paintFrame(pose: GardenArt.Pose, step: Int) {
        lastStep = step
        bitmap.setPixels(art.draw(spirit,adult,pose,step,minuteOfDay),0,art.width,0,0,art.width,art.height)
        invalidate()
    }

    private fun tick() {
        if (!visible) return
        val frame = motion.sample(now())
        if (frame.pose != lastPose) {
            lastPose = frame.pose
            onMotion?.invoke(frame.pose)
        }
        if (!ValueAnimator.areAnimatorsEnabled()) {
            paintFrame(frame.pose,11)
            return
        }
        paintFrame(frame.pose,frame.step)
        postDelayed(update,GardenMotion.FRAME_MS - now() % GardenMotion.FRAME_MS)
    }

    // 由宿主显式通知前台、标签和选宠状态。仅靠父布局的可见性回调会错过首次选宠。
    fun setPlaying(isVisible: Boolean) {
        if (!live || visible == isVisible) return
        if (isVisible) {
            resumedAt = SystemClock.uptimeMillis()
            visible = true
            tick()
        } else pause()
    }

    private fun pause() {
        elapsed = now()
        visible = false
        removeCallbacks(update)
    }

    override fun onDetachedFromWindow() {
        pause()
        super.onDetachedFromWindow()
    }
    override fun onDraw(canvas: Canvas) {
        dest.set(0,0,width,height)
        canvas.drawBitmap(bitmap, null, dest, paint)
    }
}
