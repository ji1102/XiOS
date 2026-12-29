# 熹仔安卓测试版 0.2.5

[下载 APK](https://github.com/ji1102/XiOS/releases/download/v0.2.5/XiZai-v0.2.5.apk) · [昼夜预览](../docs/昼夜同步.png) · [核心规则](../docs/宠物核心系统.md)

安卓 8 及以上。可从 [GitHub Releases](https://github.com/ji1102/XiOS/releases) 下载安装包，也可以从电脑复制到手机。与 0.2.4 的包名、签名和权限一致，版本代码升至 11。请保留旧版，直接覆盖安装。手机离线使用无需升级方屏。真机覆盖安装待验证。

## 不接方屏也能玩

1. 「家园」选一只精灵。点图或「摸摸头」增加亲密，「打招呼」和「陪一会」增加陪伴，「去探索」增加探索。精灵累了、睡了或收到「晚点聊」时可以拒绝探索。
2. 「和我聊聊」输入最多 80 个字符。使用本地短句，未接大模型。只有勾选记住或直接在「手记」里写入才会保存。可以查看、改写和忘掉。手机仅在家园前台尝试主动问候，默认每天最多 3 次，间隔至少 2 小时，21 点到次日 8 点静默。点「晚点聊」暂停一小时，可提前恢复。每只精灵可单独关闭主动问候。
3. 「手记」显示相伴天数、三条路线和进化方向。每条路线每天最多记 3 次。每天首次有效相处算一天，错过不扣分。满 15 天且领先至少 2 分时自动定形，接近时可选择。切换精灵会读回各自的存档。像素稿用爱心、光环和翼饰区别三种成年路线。
4. 「家园 → 小动作」可以点播打哈欠、伸懒腰、张望、偷看和揉脸。清醒时会自行轮换五种动作，睡觉时呼吸。待机方屏只跟随手动点播。换宠、离开家园或切到后台时停帧。关闭系统动画时显示静态姿势。动作播放不给成长加分。

## 口袋工具

- 「答案之书」共 200 页，随缘决的 185 条回答去重后为 184 条，另保留旧版 8 条并新增 8 条。点按钮或结果翻下一页。每轮翻完才重新洗牌，相邻两轮也不会立即重复。手机保留翻页进度，换宠或重启不重置。
- 「掷硬币」显示正反面。「掷骰子」可选 1～6 颗，逐颗显示点数并计算总和。「随机数字」提供 1～10、1～100、1～1000 三个快捷范围，可手动输入含负数的整数区间，包含两端。点结果可以按原设置再来一次。
- 上述工具可离线使用。方屏专注计时、目标和统计仍在工具页，与手机养成无关。

## 方屏同步

**昼夜**　0.2.5 的家园和选宠画面按手机当地时间自动变化，无需定位或联网。05:00 进入晨曦，08:00 转白天，17:00 转晚霞，19:00 进入星夜。每个分界前 15 分钟按分钟渐变。换景不会改变作息、亲密或成长。关闭系统动画仍可换景。

**方屏**　两端同步换景需配套的[昼夜固件](../pet/README.md#方屏跟随手机)。连接后回「家园」，选中精灵并看到「方屏已跟随手机」。手机发送动作编号和当地时间，方屏本地播放并自行走时，起始时刻会有蓝牙延迟。上部取手机花园中间部分，底部显示亲密和五株花苗。方屏邀请、计时和工具会临时占用部分画面。旧固件 `d828741` 仍可跟随精灵，背景固定，升级提示在「设备」页。

**进度**　亲密取当前精灵手记的亲密分。亲密、陪伴和探索的有效分数合计达到 1、3、7、15、30 时，分别开放一朵花。沿用每条路线每天 3 次的上限。切换精灵时一起切换，重连不会加分。断线回到方屏自己的养成记录。手机不发送聊天内容或手记。

**工具**

在「设备」连接支持[工具显示](../pet/README.md#工具显示)的方屏。回到「工具」，看到「方屏同步已开启」即可试用。手机只抽取一次，待机显示结果约 8 秒，息屏时会唤醒。短按 BOOT 提前收起。计时、配对和配网优先，旧固件和离线时只看手机。断开后不补发。

| 手机上点什么 | 方屏显示什么 |
| --- | --- |
| 掷硬币、随机数字、掷骰子 | 金色正面或薄荷色反面、有符号整数、各颗骰子的点数和合计 |
| 答案之书、随缘抽签 | 页码和原句、签号与签级、吉凶和签题。详细签语留在手机 |
| 六爻起卦、圣杯占卜 | 每次更新一爻，金点标出动爻。有变化时第 4 秒切至变卦。筊杯显示左右阴阳与杯名 |
| 今日宜忌 | 先宜后忌，各显示 6 秒 |

![方屏固件绘图预览，电脑生成](../docs/方屏工具.png)

## 随缘小铺

在「工具」向下看。以下四项改编自随缘决，只供娱乐。无需联网，不影响宠物成长，也不会把结果写进手记。

- **随缘抽签**有 60 支签，连续抽取避开上一签。保留五种分级，部分签题和全部签语改成日常陪伴的口吻。
- **今日宜忌**按手机当天日期查农历，取 4～5 条宜和 3～4 条忌。闰月单独计算。每次打开按日期生成趣味小事，同日可重复查看。
- **圣杯占卜**模拟同时掷两枚筊杯。一阴一阳为圣杯，两阳为笑杯，两阴为阴杯。
- **六爻起卦**每次摇三枚钱，由初爻到上爻共六次。上方显示本卦和动爻，有变化时同时显示变卦。下方按上爻到初爻展示每爻的干支、五行、六亲、六神、世应。点「收好」后在当日同一次 App 会话可接着摇，应用重启不保存。六次完成可重新起卦。

[算法](app/src/main/java/cn/xios/xizai/FolkGames.kt)使用[卦表](app/src/main/java/cn/xios/xizai/Readings.kt)中的上下卦组合查找名称和判词，避免将按八宫分组的资料误当作按上下卦顺序排列的数组。内外卦相同时仍分别读取内外三爻。

## 专注目标和重连小结

- 「工具」中点「每天 4 轮 · 调整」，可选 1～12 轮。目标保存在本机，不改变专注时长。工具页显示还差几轮。
- 「近 7 天」只累计今天和前六个自然日内能确定日期的专注。「最近的专注记录」最多列出七个有记录的日子，可能早于这个范围。
- C3 只提供累计值。手机当天第一次同步时确定起点，之后的同日增量计入当天。重连时还会单列上次同步后新增的轮数和分钟。跨天重连时不猜测这些轮次的完成日期。累计值回退时重新确定起点。
- 旧版没有按设备区分历史。升级时将能识别的旧记录归给当时已记住的设备，保留旧数据。若没有记住设备，旧记录不会自动分配。以后按设备分别记录。

**一分钟验收**　先确认已连上熹仔，记下轮数、目标和原时长。在同一天将专注和休息各设为 1 分钟，开始后关闭手机蓝牙，保持 C3 供电。进入休息后打开蓝牙，回 App 点「重连」。应看到上次同步后新增 1 轮、1 分钟。再重连一次，数字不应继续增加。回到待机后恢复原设置。完成测试会真实增加一轮专注。

## 连接方屏

1. 给熹仔通电，开启蓝牙。在「设备」里点「重连」或「扫描 XIZAI」后允许附近设备权限。安卓 8～11 扫描还需要位置权限和定位开关。已有权限且记住地址时会尝试自动重连。
2. 点列表里的 XIZAI 设备。首次配对时在系统弹窗或通知栏输入方屏六位 `PAIR CODE`。已有效绑定时可直接读状态。网页 PIN 和热点密码彼此独立。
3. 连接后方屏自动接收手机当前精灵。已连接时点「重连」只刷新状态。旧固件拒绝跟随请求后仍保留原来的工具、互动和计时能力。
4. 「设备」区分手机进度和断开后的独立存档。只有回应方屏主动邀请才会增加独立存档的花朵。没有花园特征时提示「当前固件未支持花园」。收到损坏或不同版本的帧会暂时隐藏板端数值，等下次轮询。
5. 在「工具」试开始、暂停、继续和取消。在「设备」待机时可设时长、亮度和息屏。

计时、累计轮数和设置以 C3 为准。手机每日记录只统计从当天首次同步起观察到的增量，无法还原离线期间每一轮的日期。App 没有联网权限。连接不顺时仍可用[热点网页](../pet/README.md)。

如果提示没收到任何广播，先看手机蓝牙开关和 App 权限。如果收到广播但没找到熹仔，确认已通电、其他设备未占用蓝牙连接。若手机系统中已有配对但 App 未列出设备，开启蓝牙后可点「重连」刷新。连接超时后记录「蓝牙设备」下方的提示，反馈时隐藏配对码、设备地址和密码。

### 0.1.3 配对验证

初次连接时，C3 主动请求加密。App 提前监听系统绑定事件，发现系统已在配对就等待，避免再发一次配对请求。若没有配对事件，App 会尝试读取需要验证的状态特征。只有收到有效状态才显示已连接。旧固件不会主动发起请求，单独更新 App 不能保证出现弹窗。

首次配对无需按键。若手机有配对通知，点开后只在安卓系统窗口输入 C3 上的六位码。已有有效绑定时再次连接通常不需要输入码。

### 重复配对时屏幕没有六位码

以下步骤适用于开机显示 `OPEN APP` 的新版 C3 固件。首次连接和正常重连直接用 App，只有旧绑定失效时才需要走网页。如果能读串口，反复出现 `repeat pairing requested` 表示 C3 存有该设备的旧绑定。

1. 在 App 点「断开/换设备」。用手机按[网页连接说明](../pet/README.md#第一次连接)登录熹仔控制台。无需按 BOOT，网页由 C3 自己提供，不经过校园网。
2. 打开「网络」，点「授权蓝牙重新配对（60 秒）」并确认。**60 秒内**回到 App，重新扫描并选择自己的熹仔。授权只供下一次重复配对请求使用，超时或用过后需在网页重新确认。
3. 看到新码时在安卓配对请求中输入。确认 App 显示倒计时且控制生效。若仍失败，记录手机错误和板上显示的页面类型，不要反复清除绑定。

## 开发复测

用 Android Studio 打开 `android` 目录，建议 JDK 17、Gradle 8.9、Android SDK 35。在本机已有 Gradle 时可执行 `gradle :app:assembleDebug`。此路径待复测。现有 APK 用本机 AAPT2、Kotlin 编译器、D8 和 apksig 打包，包名由 `applicationId` 提供。自行编译的签名若不同，覆盖安装会被拒绝。卸载旧版会删除手机本地记录。

在仓库根目录打开 PowerShell，准备好 GCC、ESP-IDF 的 cJSON、Kotlin 和 Java 后运行以下命令。测试通过标准输入输出把 Kotlin 指令交给实际 C 控制层，再让 Kotlin 解析返回的 20 字节状态。用模拟时间验证互动动作、暂停、恢复、跨专注结束时刻读取、过期指令和单次计分。测试管道同时输出动作、帧号和独立的 16 字节花园帧。测试不覆盖无线传输、手机界面和屏幕渲染。

```powershell
$j = "$env:IDF_PATH/components/json/cJSON"
gcc -std=c11 -O2 -Ipet/main "-I$j" pet/main/pet.c pet/main/control.c pet/main/link.c "$j/cJSON.c" android/tests/peer.c -o "$env:TEMP/xizai-peer.exe"
$src = "android/app/src/main/java/cn/xios/xizai"
kotlinc "$src/Protocol.kt" "$src/Discovery.kt" "$src/FocusLog.kt" "$src/FocusDiary.kt" android/tests/FocusLogTest.kt android/tests/ProtocolTest.kt -include-runtime -d "$env:TEMP/xizai-test.jar"
java -jar "$env:TEMP/xizai-test.jar" "$env:TEMP/xizai-peer.exe"
```

手机端的规则和像素画也可在普通 JVM 上验证。最后一个参数指定预览图的输出位置，省略时只做断言。

```powershell
$src = "android/app/src/main/java/cn/xios/xizai"
kotlinc "$src/companion" "$src/Daylight.kt" "$src/GardenArt.kt" "$src/AtHome.kt" android/tests/PocketTest.kt -include-runtime -d "$env:TEMP/xizai-pocket.jar"
java -jar "$env:TEMP/xizai-pocket.jar" "$env:TEMP/xizai-garden.png"
kotlinc "$src/companion" "$src/Daylight.kt" "$src/GardenArt.kt" "$src/GardenMotion.kt" "$src/Protocol.kt" "$src/BookPages.kt" "$src/PocketGames.kt" android/tests/MotionToolsTest.kt -include-runtime -d "$env:TEMP/xizai-motion.jar"
java -jar "$env:TEMP/xizai-motion.jar"
kotlinc "$src/GardenLots.kt" "$src/Readings.kt" "$src/FolkGames.kt" android/tests/FolkGamesTest.kt -include-runtime -d "$env:TEMP/xizai-folk.jar"
java -jar "$env:TEMP/xizai-folk.jar"
```

下面的联测将手机工具结果交给 C3 的接收与绘图代码。JVM 从进程管道读回像素并保存方屏预览。可选的最后两条命令从同一套词表重新生成字模，先将环境变量 `NOTO_SC_MEDIUM` 设为字体文件路径。

```powershell
$j = "$env:IDF_PATH/components/json/cJSON"
$src = "android/app/src/main/java/cn/xios/xizai"
$data = @("$src/GardenLots.kt","$src/Readings.kt","$src/FolkGames.kt","$src/BookPages.kt")
gcc -std=c11 -O2 -Ipet/main "-I$j" pet/main/pet.c pet/main/control.c pet/main/link.c pet/main/scene.c pet/main/idle.c pet/main/tool_scene.c "$j/cJSON.c" android/tests/tool_peer.c -o "$env:TEMP/tool-peer.exe"
kotlinc @data "$src/Protocol.kt" "$src/ToolResult.kt" android/tests/ToolLinkTest.kt -include-runtime -d "$env:TEMP/tools.jar"
java -jar "$env:TEMP/tools.jar" "$env:TEMP/tool-peer.exe" "$env:TEMP/xizai-tools.png"
kotlinc @data android/tests/MakeToolText.kt -include-runtime -d "$env:TEMP/text.jar"
java -jar "$env:TEMP/text.jar" "$env:NOTO_SC_MEDIUM" pet/main/tool_text.h
```

[界面测试](app/src/test/java/cn/xios/xizai/GardenUiTest.kt) 使用 JUnit 4 和 Robolectric 4.16.1 模拟 Android 15。可在 Android Studio 运行，或在 android 目录执行 `gradle :app:testDebugUnitTest`。本次用本地 Kotlin 编译器和 JDK 25 的 JUnitCore 运行，11 个测试通过。新增的三项覆盖静态预览和禁动画时换景、校时避让动作及计时、旧板回退和重连。配对记录使用合成数据。实际连接和真机渲染需单独确认。
