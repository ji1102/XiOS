package cn.xios.xizai

import cn.xios.xizai.companion.*
import kotlin.math.*
import kotlin.random.Random

/** 同一张像素画用于安卓画布和 JVM 预览。画面中的小草不表示设备的花朵数。 */
class GardenArt {
    enum class Pose { IDLE, PAT, WAVE, SLEEP, FIND, YAWN, STRETCH, LOOK, PEEK, CHEEK, STAY }
    val width = 160
    val height = 100
    val pixels = IntArray(width * height)
    private val ink = 0x342c53
    private val cream = 0xfff5cc
    private val gold = 0xffc362
    private val pink = 0xff8992
    private val mint = 0x92ecbf

    private fun box(x: Int, y: Int, w: Int, h: Int, color: Int) {
        val a = x.coerceIn(0, width)
        val b = (x + w).coerceIn(0, width)
        for (j in max(0, y) until min(height, y + h))
            pixels.fill(color or (255 shl 24), j * width + a, j * width + b)
    }
    private fun oval(x: Int, y: Int, rx: Int, ry: Int, color: Int) {
        for (i in -ry..ry) {
            val dx = (rx * sqrt(1.0 - i * i.toDouble() / (ry * ry))).roundToInt()
            box(x - dx, y + i, dx * 2 + 1, 1, color)
        }
    }
    private fun star(x: Int, y: Int, r: Int, c: Int) {
        box(x - r, y, r * 2 + 1, 1, c); box(x, y - r - 1, 1, 2 * r + 3, c)
        if (r > 1) box(x - 1, y - 1, 3, 3, c)
        box(x, y, 1, 1, 0xffffff)
    }
    private fun heart(x: Int, y: Int, c: Int) {
        box(x - 4, y - 2, 4, 2, c); box(x + 1, y - 2, 4, 2, c)
        box(x - 5, y, 11, 2, c)
        for (i in 0..4) box(x - 4 + i, y + 2 + i, 9 - i * 2, 1, c)
        box(x - 3, y - 1, 2, 2, cream)
    }
    private fun pine(x: Int, y: Int, h: Int, c: Int) {
        box(x - 1, y - h / 2, 3, h / 2, c)
        for (i in 0 until h * 4 / 5) {
            val dx = i / 5 + (i % (h / 4)) / 3
            box(x - dx, y - h + i, dx * 2 + 1, 1, c)
        }
    }
    private fun meadow() {
        val r = Random(871)
        val sky = intArrayOf(0x252452,0x303068,0x3b3a7a,0x4e488f,0x6156a0,0x7861a4,
            0x986da7,0xbb7fa4,0xe0939b,0xffb38f,0xffd29e)
        sky.forEachIndexed { i, c -> box(0, i * 6, width, 6, c) }
        repeat(75) { box(r.nextInt(width),r.nextInt(41),1,1,if (it%3 == 0) cream else 0xafa8ee) }
        oval(29, 17, 8, 8, cream)
        oval(32, 14, 7, 7, sky[2])
        for ((x,y) in listOf(49 to 13, 106 to 9, 133 to 25, 11 to 34, 93 to 21)) star(x,y,1,cream)
        for ((x,y) in listOf(34 to 35, 123 to 39, 151 to 29, 4 to 43)) {
            box(x-12,y,24,2,0xe39aa5);box(x-6,y-2,12,2,0xd48eb2);box(x+4,y+3,18,1,0xf5a49c)
        }
        for (x in 0 until width) {
            box(x, 54 + (6*sin(x*0.077) + 2*cos(x*0.21)).toInt(), 1, 29, 0x77568a)
            box(x, 61 + (4*cos(x*0.076) + 3*sin(x*0.097)).toInt(), 1, 28, 0x4a477a)
        }
        repeat(31) { pine(r.nextInt(width), 69+r.nextInt(5), r.nextInt(8,19),0x3b4266) }
        box(0,70,width,30,0x283951)
        for (x in listOf(2,13,23,143,151,158)) pine(x,77,r.nextInt(32,59),0x233955)
        // 远处小木屋与亮着灯的窗子。
        box(120,56,17,12,0x633e56)
        box(132,46,3,10,0x442e50)
        for(i in 0..9) box(128-i,47+i,i*2+3,1,if (i<8) 0xa45569 else 0x432942)
        box(122,60,5,5,gold);box(131,60,4,8,ink);box(124,60,1,5,0x9f5863)
        box(122,62,5,1,0x9f5863);box(133,42,3,2,0xd595b0);box(135,39,4,2,0xcc8aad)
        for(x in -4..162 step 10) {
            box(x,67,10,2,0x75495d);box(x,67,10,1,0xb16f69)
            box(x,64,3,10,0x794a57); box(x,64,3,1,0xffb977)
        }
        oval(80,91,109,21,0x295458)
        oval(80,88,85,17,0x397269)
        oval(80,81,56,11,0x579578)
        oval(80,79,36,6,0x7bb887)
        repeat(160) {
            val x = r.nextInt(width); val y = r.nextInt(74,100)
            if (x !in 47..113 || y > 87) {
                val col = if(it%3 == 0) 0x7db98a else 0x325f60
                box(x,y,r.nextInt(1,5),1,col)
                if (it%4 == 0) box(x+1,y-2,1,2,col)
            }
        }
        for(x in listOf(0,8,16,24,32,123,137,145,152,159)) {
            val y = 99 - abs(x-80)/6 + r.nextInt(-2,4)
            oval(x,y,11,8,0x1e4152);oval(x-1,y-3,8,6,0x235961)
            oval(x+3,y-8,2,3,0x459479)
        }
        for(x in listOf(8,20,33,43,112,126,141,153)) {
            val y = r.nextInt(61,88)
            star(x,y,1,gold)
        }
    }
    private val field by lazy { meadow(); pixels.clone() }

    fun draw(spirit: Spirit, adult: Route?, pose: Pose, step: Int = 0): IntArray {
        field.copyInto(pixels)
        // 动作 24 帧。眼睛先转，头和手随后跟上，脚掌留在草地上。
        val t = step % 48
        fun pulse(start: Int, duration: Int): Double {
            if (t !in start..start+duration) return 0.0
            return sin(PI * (t-start)/duration)
        }
        val reach = pulse(0,23)
        val beat = sin(PI*t/4)
        val breath = sin(PI*t/12)
        val sway = sin(PI*t/8)
        val look = when(pose) {
            Pose.LOOK -> -pulse(0,10) + pulse(11,11)
            Pose.FIND -> -cos(PI*t/23)
            Pose.PEEK -> pulse(9,11)
            else -> 0.0
        }
        val lean = when (pose) {
            Pose.LOOK -> -pulse(2,10)+pulse(13,10)
            Pose.WAVE -> -reach * 0.55
            Pose.PEEK -> pulse(10,12)
            Pose.FIND -> look * reach
            else -> 0.0
        }
        val x = 80 + (lean * 4).roundToInt()
        val y = 57 + when (pose) {
            Pose.PAT -> (3 * (pulse(0,10)+pulse(11,11))).roundToInt()
            Pose.STRETCH -> (-5*reach).roundToInt()
            Pose.YAWN -> (-3*reach).roundToInt()
            Pose.PEEK, Pose.STAY -> (3*reach).roundToInt()
            Pose.SLEEP -> 2 + (breath*1.5).roundToInt()
            Pose.CHEEK -> (beat * reach).roundToInt()
            else -> -breath.roundToInt()
        }
        val blink = (t == 11 || t == 39) && pose == Pose.IDLE
        val flutter = (sway * 2).roundToInt()
        if (t != 0) {
            star(43 + flutter,69 - (breath*3).roundToInt(),1,gold)
            star(116 - flutter,77 + (sway*3).roundToInt(),1,cream)
        }
        fun dot(a: Int, b: Int, w: Int, h: Int, c: Int) = box(x+a,y+b,w,h,c)
        fun blob(a: Int, b: Int, w: Int, h: Int, c: Int) = oval(x+a,y+b,w,h,c)
        fun leaf(a: Int, b: Int, sign: Int, c: Int) {
            for (j in 0..9) {
                val dx = min(j+1,10-j)
                dot(a+sign*j-dx,b-j,2*dx+1,1,c)
            }
        }
        val light = when(spirit) {
            Spirit.SUN -> 0xfff9dc
            Spirit.WIND -> 0x9cf2db
            Spirit.CLOUD -> 0xfff7ff
            Spirit.WATER -> 0x77d9ff
            Spirit.BUD -> 0xffdf97
            Spirit.MOUNTAIN -> 0xbea2d5
        }
        val shade = when(spirit) {
            Spirit.SUN -> 0xffc686
            Spirit.WIND -> 0x4ab3ae
            Spirit.CLOUD -> 0xcbb9ef
            Spirit.WATER -> 0x5084ce
            Spirit.BUD -> 0xc5794c
            Spirit.MOUNTAIN -> 0x866fa6
        }
        oval(80,79,22,3,0x366659)
        if (adult == Route.EXPLORE) for (sign in listOf(-1,1)) {
            for(i in 0..2) {
                val a = sign*(26-i*3)
                blob(a,-5+i*6,12-i*2,4,ink)
                blob(a,-6+i*6,10-i*2,3,if(i==1) gold else cream)
            }
        }
        if (adult == Route.COMPANY) {
            blob(0,-29,18,4,gold);blob(0,-29,15,2,0x7663a4)
            star(x+16,y-30,2,cream)
        }
        when(spirit) {
            Spirit.SUN -> {
                for(i in -1..1) star(x+i*(10+flutter),y-28+abs(i)*4-flutter,if(i==0) 4 else 1,gold)
                dot(-1,-24-flutter,3,6+flutter,gold)
            }
            Spirit.WIND -> {
                blob(22,7+flutter,11,9,ink);blob(22,6+flutter,9,7,mint);blob(22,5+flutter,6,4,ink)
                blob(21,6+flutter,4,2,mint); dot(19,3+flutter,4,3,mint)
                leaf(0,-15,1,mint);leaf(5,-13,1,0x51bba3)
            }
            Spirit.WATER -> {
                dot(16,7,13,2,shade);dot(27,3,2,6,light);blob(29,1,4,5,light)
                blob(28,-1,1,1,cream);blob(-9,-24+flutter,3,3,light);blob(-2,-29-flutter,1,1,cream)
            }
            Spirit.BUD -> {
                dot(-1,-24,3,11,ink);leaf(flutter,-21,1,0x78de72);leaf(-1+flutter,-18,-1,0xb5ed7b)
                if (adult == Route.CLOSE) { blob(10,-26,5,4,pink);blob(10,-26,2,2,cream) }
            }
            Spirit.CLOUD, Spirit.MOUNTAIN -> Unit
        }
        for(sign in listOf(-1,1)) {
            val foot = 80+sign*9
            if (y < 56) box(foot-3,y+13,7,74-y-12,shade)
            oval(foot,74,6,4,ink); oval(foot,74,4,2,shade)
        }
        // 先画统一轮廓，再叠下缘阴影和亮面，保留每种元素独有的剪影。
        fun body(expand: Int, lift: Int, c: Int) {
            fun shape(a: Int,b: Int,w: Int,h: Int) = blob(a,b-lift,w+expand,h+expand,c)
            shape(0,2,18,15)
            when(spirit) {
                Spirit.SUN -> { shape(0,-5,14,11);shape(0,-11,8,8) }
                Spirit.CLOUD -> { shape(0,-8,13,12);shape(-13,flutter,11,11);shape(13,-flutter,11,11) }
                Spirit.MOUNTAIN -> { shape(-7,-8,10,14);shape(9,-5,9,12);shape(0,7,21,9) }
                Spirit.WATER -> {
                    val fin = if (pose == Pose.STRETCH) (7*reach).roundToInt() else 0
                    val wave = if (pose == Pose.WAVE) ((7+beat*5)*reach).roundToInt() else 0
                    shape(0,-5,14,10);shape(-18,1+flutter-fin,12,5);shape(18,1-flutter-fin-wave,12,5)
                }
                Spirit.WIND -> { shape(5,-8,12,9);shape(12,-12,9,4) }
                Spirit.BUD -> shape(0,-4,16,12)
            }
        }
        body(2,0,ink); body(0,0,shade); body(-1,2,light)
        if (spirit == Spirit.WATER) blob(0,9,12,5,cream)
        if (spirit == Spirit.MOUNTAIN) {
            blob(-7,-17,7,4,0x7ad391);blob(7,-13,5,3,0x90dc9d)
            if(adult==Route.COMPANY) pine(x+1,y-14,14,0x256661)
        }
        if (spirit == Spirit.BUD) { dot(-5,9,11,5,shade);dot(-4,10,9,1,cream) }
        dot(-10,-10,5,2,0xffffff);dot(-12,-8,2,2,0xffffff)
        for(sign in listOf(-1,1)) {
            val a = sign * 7 + (look*3).roundToInt()
            blob(sign*12,5,3,1,pink)
            when {
                blink || pose == Pose.SLEEP ||
                    (pose == Pose.STAY && t in 4..20) ||
                    (pose == Pose.YAWN && t in 4..18) ||
                    (pose == Pose.PEEK && t in 4..16 && sign < 0) -> dot(a-2,2,5,2,ink)
                (pose == Pose.PAT || pose == Pose.CHEEK || pose == Pose.STRETCH) && t in 2..20 -> {
                    dot(a-2,0,5,2,ink);dot(a-3,2,2,1,ink);dot(a+2,2,2,1,ink)
                }
                else -> { blob(a,1,2,3,ink);dot(a-1,-1,2,2,0xffffff) }
            }
        }
        val smile = (look * 2).roundToInt()
        if (pose == Pose.YAWN && t in 2..20) {
            val open = (pulse(2,18)*4).roundToInt()
            blob(0,6,2+open/2,1+open,ink)
            if (open > 2) blob(0,6+open-1,2,1,pink)
        } else {
            dot(smile-2,4,1,2,ink);dot(smile+2,4,1,2,ink);dot(smile-1,5,3,2,ink)
        }
        if(adult==Route.CLOSE) heart(x,y+10,pink)
        // 手和小鳍在眼睛前面，可以遮住脸再悄悄探头。
        for (sign in listOf(-1,1)) {
            var arm = 16.0
            var hand = 8.0
            when (pose) {
                Pose.WAVE -> if (sign > 0) { arm += (3+beat*3)*reach; hand -= (13+flutter)*reach }
                Pose.STRETCH -> { arm += 3*reach; hand -= 18*reach }
                Pose.PEEK -> {
                    val shut = if (sign > 0) min(1.0, pulse(0,13)*1.8) else min(1.0,reach*2)
                    arm -= 9*shut; hand -= 7*shut
                }
                Pose.CHEEK -> { arm -= (5+beat*sign*2)*reach; hand -= (2+beat*2)*reach }
                Pose.YAWN -> if (sign < 0) { arm -= 12*reach; hand += 2*reach }
                Pose.STAY -> { arm -= 10*reach; hand += 2*reach }
                Pose.PAT -> { arm -= 4*reach; hand -= 3*reach }
                else -> Unit
            }
            if (spirit == Spirit.WATER && arm >= 16.0) continue
            val a = arm.roundToInt()*sign
            val b = hand.roundToInt()
            if (b < 0) {
                blob(17*sign,b/2+1,4,6,ink)
                blob(17*sign,b/2+1,3,5,shade)
            }
            blob(a,b,5,5,ink);blob(a,b-1,4,4,light)
        }
        when(pose) {
            Pose.PAT -> if (t in 1..21) heart(x+22+flutter,y-12-t,pink)
            Pose.WAVE -> if (t in 1..21) { star(x+29,y-12+flutter,2,gold);star(x+25,y-20-flutter,1,cream) }
            Pose.FIND -> {
                val sx = 80+(look*38).roundToInt()
                val sy = 43-(reach*28).roundToInt()
                star(sx,sy,4,gold);star(sx-7,sy+flutter,1,cream)
            }
            Pose.STAY -> if (t in 5..19) heart(x+24,y-14-flutter,cream)
            Pose.SLEEP -> for (i in 0..1) {
                val a = 20+i*9+flutter; val b = -12-i*10-(t%12)/2
                dot(a,b,6,2,cream);dot(a,b+6,6,2,cream)
                for(j in 1..4) dot(a+5-j,b+j+1,2,1,cream)
            }
            else -> Unit
        }
        return pixels
    }
}
