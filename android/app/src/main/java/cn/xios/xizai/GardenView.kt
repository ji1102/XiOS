package cn.xios.xizai

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.View
import cn.xios.xizai.companion.*

class GardenView(context: Context) : View(context) {
    private val art = GardenArt()
    private val bitmap = Bitmap.createBitmap(art.width, art.height, Bitmap.Config.ARGB_8888)
    private val paint = Paint().apply { isFilterBitmap = false }
    private val dest = Rect()
    private var animation: ValueAnimator? = null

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

    fun show(spirit: Spirit, adult: Route?, pose: GardenArt.Pose) {
        animation?.cancel()
        fun render(step: Int) {
            bitmap.setPixels(art.draw(spirit, adult, pose, step), 0, art.width, 0, 0, art.width, art.height)
            invalidate()
        }
        render(0)
        if (pose == GardenArt.Pose.IDLE || pose == GardenArt.Pose.SLEEP ||
            !ValueAnimator.areAnimatorsEnabled()) return
        animation = ValueAnimator.ofInt(0, 3, 0).apply {
            duration = 480L
            var previous = 0
            addUpdateListener {
                val step = it.animatedValue as Int
                if (previous != step) { render(step); previous = step }
            }
            start()
        }
    }
    override fun onDetachedFromWindow() {
        animation?.cancel()
        super.onDetachedFromWindow()
    }
    override fun onDraw(canvas: Canvas) {
        dest.set(0,0,width,height)
        canvas.drawBitmap(bitmap, null, dest, paint)
    }
}
