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
            // 小松树也用于岩岩的成年造型，只有两侧高松分出大枝。
            val dx = if (h >= 24) i / 6 + (i % (h / 5)) * 2 / 3 else i / 5 + (i % (h / 4)) / 3
            box(x - dx, y - h + i, dx * 2 + 1, 1, c)
        }
    }
    // 四幅图共用地形和取样顺序。方屏用同一坐标的晨、昼、暮、夜四种颜色作为一个索引。
    private inner class Landscape(private val phase: Int) {
        private fun tone(dawn: Int, day: Int, dusk: Int, night: Int) = when (phase) {
            0 -> dawn
            1 -> day
            2 -> dusk
            else -> night
        }

        fun paint() {
            sky()
            hills()
            cottage()
            meadow()
        }

        private fun sky() {
            val bands = when (phase) {
                0 -> intArrayOf(0x898cd8,0xa39fe5,0xbcb2ea,0xd7c1e5,0xf2cbdb,0xffd5c1,0xffdfac,0xffecbe,0xfff2cd)
                1 -> intArrayOf(0x448ddd,0x509fe8,0x5bb0ef,0x69c0f4,0x7ecef7,0x95dcf9,0xace7fa,0xc0eff9,0xd8f6f9)
                2 -> intArrayOf(0x574d9b,0x7857a6,0xa260a2,0xc96a96,0xe97788,0xff9174,0xffae70,0xffcd82,0xffdf97)
                else -> intArrayOf(0x14183e,0x1a2051,0x222964,0x2b3274,0x373e84,0x494b94,0x61599f,0x826ba8,0xa77fae)
            }
            bands.forEachIndexed { i, c -> box(0, i * 6, width, 6, c) }
            if (phase == 0 || phase == 2) {
                // 山谷里的低日。两条薄云掠过下缘，山脊遮住日轮底部。
                oval(42, 40, 14, 14, if (phase == 0) 0xffdcc1 else 0xff996b)
                oval(42, 40, 11, 11, if (phase == 0) 0xffe9b0 else 0xffba61)
                oval(42, 40, 9, 9, if (phase == 0) 0xfffcd7 else 0xfff6ad)
                box(27, 42, 13, 1, bands[7])
                box(46, 44, 17, 1, bands[7])
                for ((x,y) in listOf(69 to 12, 77 to 8, 82 to 13)) {
                    box(x-2,y,2,1,bands[0]); box(x,y+1,1,1,bands[0]); box(x+1,y,2,1,bands[0])
                }
            } else if (phase == 1) {
                oval(108, 16, 11, 11, 0x96d7f3)
                oval(108, 16, 9, 9, 0xffdd70)
                oval(108, 16, 7, 7, 0xfffbc0)
                for (s in listOf(-1,1)) {
                    box(108,15+13*s,1,3,0xfff5a5)
                    box(107+13*s,16,3,1,0xfff5a5)
                    for (t in listOf(-1,1)) box(107+10*t,15+10*s,2,2,0xfff5a5)
                }
            } else {
                val stars = Random(871)
                repeat(68) { box(stars.nextInt(width),stars.nextInt(44),1,1,if (it%3 == 0) cream else 0x9597db) }
                for ((x,y) in listOf(16 to 15, 57 to 7, 71 to 16, 88 to 8, 126 to 7, 133 to 29, 34 to 33)) {
                    star(x,y,1,cream)
                }
                oval(108,16,11,11,0x39427d)
                oval(108,16,8,8,0xffefb0)
                oval(111,13,7,7,0x39427d)
                star(113,14,1,cream)
            }
            cloud(41, 18, 5)
            cloud(9, 32, 4)
            cloud(139, 24, 4)
            cloud(60, 28, 2)
            val wisp = tone(0xffefda,0xeafaff,0xffbf82,0x635ca2)
            box(17,22,10,1,wisp); box(85,26,9,1,wisp)
            box(103,34,16,1,wisp); box(117,32,7,1,wisp)
        }

        private fun cloud(x: Int, y: Int, r: Int) {
            val top = tone(0xfff3da,0xfffefa,0xb65b8e,0x303574)
            val mid = tone(0xffdbcc,0xddf6ff,0xe8777d,0x3c4182)
            val base = tone(0xecaec7,0xb3e3fc,0xffae70,0x4b498e)
            oval(x-2*r,y-2,r+1,r,top)
            oval(x,y-r,r+2,r+2,top)
            oval(x+2*r,y-2,r+1,r-1,top)
            oval(x+r,y-1,r+1,r-1,mid)
            box(x-3*r-2,y-1,6*r+4,3,mid)
            box(x-4*r,y+1,8*r,1,base)
            box(x-2*r,y+2,4*r+2,2,base)
            box(x+2*r,y+4,2*r,1,base)
        }

        private fun hills() {
            val ridge = tone(0xc49cb8,0x8ab9df,0xba6383,0x554e83)
            val lit = tone(0xf7c5bc,0xbbe0ef,0xff986e,0x746398)
            val woods = tone(0x7f8da9,0x5d9da5,0x80557b,0x36396a)
            val mist = tone(0xffe4cd,0xacd9e6,0xe98079,0x5f578b)
            for (x in 0 until width) {
                val slope = 6*sin(x*0.077) + 2*cos(x*0.21)
                val y = 47 + slope.toInt()
                box(x,y,1,24,ridge)
                if (cos(x*0.077) < 0) box(x,y,1,2,lit)
                box(x,57 + (4*cos(x*0.076)+3*sin(x*0.097)).toInt(),1,22,woods)
            }
            // 清晨雾层沿山腰铺开，其他时段只留下远处几缕云气。
            if (phase == 0) {
                box(0,50,width,2,0xf8d6d2)
                box(0,54,width,2,0xf6d4cc)
                box(29,56,27,1,0xf6d4cc)
                box(94,58,33,1,0xf6d4cc)
            }
            box(14,49,39,1,mist); box(32,52,37,1,mist)
            box(93,51,18,1,mist); box(103,53,41,1,mist)
            val r = Random(24)
            val forest = tone(0x557591,0x357f80,0x594669,0x272e59)
            repeat(40) { pine(r.nextInt(width),72,r.nextInt(10,20),forest) }
            box(0,69,width,31,forest)
            val pineShade = tone(0x354962,0x205b63,0x393255,0x182842)
            val pineLight = tone(0x527581,0x33836e,0x714764,0x213a57)
            for ((x,h) in listOf(2 to 54, 17 to 39, 28 to 25, 142 to 45, 153 to 57, 161 to 40)) {
                pine(x,75,h,pineLight)
                pine(x + if (x < 80) -2 else 2,76,h-2,pineShade)
            }
        }

        private fun cottage() {
            val timber = tone(0x714758,0x844b42,0x6f3947,0x432c49)
            val wall = tone(0xd98573,0xe8a25c,0xc05c54,0x834756)
            val trim = tone(0xffbc89,0xffda88,0xff965d,0xb46061)
            val roof = tone(0xab5162,0xc84345,0x9e394d,0x833d57)
            val pane = tone(0xffe195,0x80dce7,0xffd467,0xffc44d)
            val smoke = tone(0xffefdf,0xe9f9ff,0xffbd97,0x7269a1)
            box(131,45,3,9,timber); box(130,45,5,2,wall)
            box(131,41,3,2,smoke); box(128,38,5,2,smoke)
            box(118,54,18,15,timber); box(119,56,16,12,wall)
            for (i in 0..10) {
                box(127-i,45+i,2*i+1,1,roof)
                box(127-i,45+i,2,1,trim)
            }
            box(116,55,23,2,timber)
            box(126,50,3,3,timber); box(127,51,1,1,pane)
            box(129,59,5,10,timber); box(130,60,3,8,roof); box(130,63,1,1,trim)
            box(120,58,8,8,timber); box(121,59,6,6,pane)
            box(121,59,6,1,if (phase == 1) 0xe7fcfc else 0xfff5b7)
            box(123,59,1,6,timber); box(121,61,6,1,timber)
            box(120,65,8,1,trim)
            box(0,68,width,3,timber); box(0,68,width,1,trim)
            for (x in -4..162 step 10) {
                box(x,65,3,10,timber); box(x,65,3,1,trim); box(x,66,1,7,wall)
            }
        }

        private fun meadow() {
            val shade = tone(0x316368,0x39875a,0x455569,0x1f4152)
            val grass = tone(0x59977e,0x74bf54,0x75805e,0x305f65)
            val fresh = tone(0x87bd89,0xa2db61,0xb59860,0x497e75)
            val light = tone(0xc5da8e,0xd2ee81,0xffbd65,0x659d83)
            oval(80,91,109,20,shade)
            oval(80,90,88,18,grass)
            oval(80,83,63,11,fresh)
            oval(80,80,39,6,light)
            val r = Random(123)
            repeat(135) {
                val x = r.nextInt(width)
                val y = r.nextInt(75,100)
                if (x !in 47..113 || y > 86) {
                    val col = if (it%3 == 0) light else if (y < 87) grass else shade
                    box(x,y,r.nextInt(1,5),1,col)
                    if (it%4 == 0) box(x+1,y-2,1,2,col)
                }
            }
            val dark = tone(0x24485c,0x1f634e,0x333754,0x162f49)
            for (x in listOf(0,9,18,26,35,125,134,142,151,160)) {
                val y = 100 - abs(x-80)/6 + r.nextInt(-2,3)
                oval(x,y,11,8,dark); oval(x-1,y-3,8,6,shade)
                oval(x+2,y-8,2,3,grass); oval(x-2,y-7,2,2,grass)
                box(x+2,y-10,1,2,fresh)
            }
            val flower = tone(0xffcaac,0xfff4dc,0xffb075,0xf7c46d)
            for ((x,y) in listOf(10 to 81, 30 to 87, 39 to 93, 117 to 91, 129 to 84, 150 to 78)) {
                box(x,y+1,1,4,grass)
                box(x-2,y,5,1,flower); box(x,y-2,1,5,flower); box(x,y,1,1,gold)
            }
            if (phase == 3) {
                for ((x,y) in listOf(25 to 61, 37 to 75, 49 to 57, 52 to 88, 109 to 68, 137 to 79)) {
                    oval(x,y,1,1,0x928858)
                    box(x,y,1,1,0xffed86)
                }
            }
        }
    }

    private companion object {
        // 所有花园视图共享静态底图，用独立画布生成，避免覆盖正在使用的精灵帧。
        val fields by lazy {
            Array(4) { phase -> GardenArt().run { Landscape(phase).paint(); pixels } }
        }
    }

    /** 返回只读缓存，顺序为晨、昼、暮、夜。 */
    fun background(phase: Int): IntArray = fields[phase]

    private var cachedMinute = Int.MIN_VALUE
    private val field = IntArray(width * height)

    fun draw(spirit: Spirit, adult: Route?, pose: Pose, step: Int = 0, minuteOfDay: Int = 1320): IntArray {
        if (cachedMinute != minuteOfDay) {
            val phase = Daylight.phase(minuteOfDay)
            val blend = Daylight.blend(minuteOfDay)
            val from = background(phase)
            if (blend == 0) from.copyInto(field)
            else {
                val to = background((phase + 1) % 4)
                for (i in field.indices) field[i] = Daylight.mix(from[i], to[i], blend)
            }
            cachedMinute = minuteOfDay
        }
        field.copyInto(pixels)
        return sprite(spirit, adult, pose, step)
    }

    /** 透明像素为 0。与 draw 一样，返回的画布会在下一次绘制时复用。 */
    fun drawSprite(spirit: Spirit, adult: Route?, pose: Pose, step: Int): IntArray {
        pixels.fill(0)
        return sprite(spirit, adult, pose, step)
    }

    private fun sprite(spirit: Spirit, adult: Route?, pose: Pose, step: Int): IntArray {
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
