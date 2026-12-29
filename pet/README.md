# 熹仔 · ESP32-C3 控制台

安卓手机可优先试用[熹仔 App](../android/README.md)。蓝牙配对使用 C3 临时显示的六位码。下方网页仍可独立使用，网页和 App 共用同一个计时器。

## 第一次连接

上电后 `OPEN APP` 页面会一直等待，直到安卓 App 成功读取受保护的蓝牙状态，或已登录的网页成功读取状态。普通连接只需打开 App，首次配对在手机系统弹窗里输入 C3 显示的六位码。整个过程不用按 BOOT。

如需网页控制或恢复旧绑定，可使用手机浏览器。

1. 给 C3 通电。屏幕顶部显示 `XIZAI-` 和四位数字。安卓手机或电脑打开 Wi-Fi，连接这个热点，密码是屏上 `WI-FI PASS` 下的 **12 位数字**。没有互联网是正常情况，选择保持连接。
2. 用浏览器地址栏打开 [http://192.168.4.1](http://192.168.4.1/)，输入屏上 `WEB PIN` 下的 **8 位数字**，保留开头的 0。热点密码和网页 PIN 是两组不同的数字。连续输错五次后等 30 秒。
3. 花园版首页可点「摸摸头」或「打招呼」。要试计时，打开「工具」，点「开始专注」，试一下暂停、继续，用「取消」结束。关浏览器或离开热点，C3 仍自己计时。重启会丢失未完成的这一轮。
4. 若系统有旧绑定却无法配对，用「网络」里的[一次性授权](../android/README.md#重复配对时屏幕没有六位码)。仅打开网页、连接热点或看见蓝牙广播都不会授予替换绑定的权限。

## 安卓读取花园

蓝牙服务为 `24a10001-4ada-4cee-a57a-e6be5d01c311`。以下写首段末位，后缀相同。协议标识 `2` 仍返回 `XIZAI/1`，状态 `3` 保持 20 字节，命令 `4` 保持原编码。三者之后追加只读花园特征 `5` 和可选工具特征 `6`。除协议标识外都要求经过验证的加密连接。

[花园帧](main/link.c)共 16 字节，多字节整数为无符号小端。读取本身不触发互动或亮屏。

| 字节偏移 | 含义 |
| --- | --- |
| 0 | 花园格式版本，当前为 1 |
| 1 | 0 空闲，1 邀请摸头，2 邀请招呼，3 收到摸头，4 收到招呼 |
| 2、3 | 依次为当前外形阶段 1～5、花朵 0～5 |
| 4～7 | 与基础状态配对的操作版本号 rev |
| 8～11 | 亲密度，含迁移保留的旧进度 |
| 12～13、14～15 | 依次为有效摸头、有效招呼次数。两者之和决定花朵，日常随手互动不会累加 |

**安卓 0.2.0 读取约定**　先读基础状态，再串行读可选花园特征。缺少特征时提示「当前固件未支持花园」，保留原有控制。读取出错、格式未知或两帧版本不同则暂不展示花园并重读，不用轮数补值。邀请和消退不一定改变 rev，不能只在 rev 改变时刷新。换设备或断开时清除上台设备的临时画面。

升级时固件通过 `gatt_layout` 记录服务布局版本，尝试通知已订阅 Service Changed 的客户端重新发现服务。旧配对的缓存刷新仍需真机验证，请勿为此清空绑定或存档。网页与方屏、蓝牙共用 [blooms](main/pet.c) 计算开花数，网页读取 `flowers`。

## 方屏跟随手机

安卓 0.2.5 完成认证、读到待机状态后，复用可选写特征 `6`。首个画面获得写入确认才显示「方屏已跟随手机」。普通命令和工具优先于排队中的画面。断开时退出跟随，保留原有板端存档。

昼夜版使用手机当地时间，05:00 晨曦、08:00 白天、17:00 晚霞、19:00 星夜。每个时段的最后 15 分钟按分钟混合背景颜色。每次收到画面都以手机时间为准，其余时间方屏用单调时钟推算，包括跨午夜。时间只保存在本次连接的内存里。手机回到前台、修改时间或时区后会校时。普通换分钟无需蓝牙写入。

旧固件 `d828741` 拒绝带时间的帧时，手机在本次连接中改发旧帧，继续跟随动作。只支持工具的固件再次拒绝时，手机停止发送画面，保留工具功能。旧手机发来的全零时间字段固定使用夜景。

[手机画面帧](../android/app/src/main/java/cn/xios/xizai/Mirror.kt)共 16 字节。类型 2 只改内存画面，不能改变计时、养成和绑定，不要求 rev。

| 偏移 | 内容 |
| --- | --- |
| 0 | 2 |
| 1 | 0～5 依次为阳光、风、云、水、芽、山 |
| 2、3 | 形态 0 未成年、1 亲密、2 陪伴、3 探索。睡眠标记 0 或 1 |
| 4～7、8 | 亲密分（小端）、花朵数 0～5 |
| 9、10 | 动作 0～10，依次为待机、摸头、招呼、睡眠、探索、打哈欠、伸懒腰、张望、偷看、揉脸、陪伴。手动唤醒标记 0 或 1 |
| 11～12 | 当地时间的日内分钟加一，小端，1～1440。0 表示旧帧 |
| 13 | 秒数 0～59。旧帧填零 |
| 14～15 | 保留，填零 |

手机绘图代码通过 [MakeSpirits.kt](../android/tests/MakeSpirits.kt) 生成共享色表和分块去重的图集。每个背景色号对应晨、昼、暮、夜四种颜色，前景精灵使用独立色号。C3 每次只解码一帧，换景只更新背景色表。修改画面后需一起生成 `spirits.dat` 和 `spirit_colors.inc`，再编译固件。下列命令从仓库根目录运行，最后一条对照实际手机画布与 C 渲染器的 120 × 100 像素区域，生成[方屏预览](../docs/方屏精灵.png)和[昼夜同步预览](../docs/昼夜同步.png)。

```powershell
$src = "android/app/src/main/java/cn/xios/xizai"
$j = "$env:IDF_PATH/components/json/cJSON"
kotlinc "$src/companion/Growth.kt" "$src/Daylight.kt" "$src/GardenArt.kt" android/tests/MakeSpirits.kt -include-runtime -d "$env:TEMP/atlas.jar"
java -jar "$env:TEMP/atlas.jar" pet/main
gcc -std=c11 -O2 -Ipet/main "-I$j" pet/main/pet.c pet/main/control.c pet/main/link.c pet/main/scene.c pet/main/idle.c pet/main/tool_scene.c pet/main/mirror.c "$j/cJSON.c" android/tests/mirror_peer.c -o "$env:TEMP/mirror-peer.exe"
kotlinc "$src/companion/Growth.kt" "$src/Daylight.kt" "$src/GardenArt.kt" "$src/Mirror.kt" android/tests/MirrorTest.kt -include-runtime -d "$env:TEMP/mirror.jar"
java -jar "$env:TEMP/mirror.jar" "$env:TEMP/mirror-peer.exe" pet/main/spirits.dat "$env:TEMP/spirits.png" "$env:TEMP/daylight.png"
```

## 工具显示

安卓 0.2.3 发现 `24a10006-4ada-4cee-a57a-e6be5d01c311` 可写时启用。由[手机编码](../android/app/src/main/java/cn/xios/xizai/ToolResult.kt)，用带响应的写操作发送。固定 16 字节，偏移 0 为格式 1，1～4 为当前 rev 的小端值，5 为下表类型，6～15 为载荷，未用字节必须补零。

| 类型 | 载荷 |
| --- | --- |
| 0 收起 | 无 |
| 1 硬币 | 1 正、0 反 |
| 2 数字 | 4 字节小端有符号整数 |
| 3 骰子 | 数量 1～6，依次跟各颗点数 1～6 |
| 4 答案、5 签 | 答案索引 0～199 或签索引 0～59 |
| 6 筊杯 | 位 0 左、位 1 右，置位为阳 |
| 7 六爻 | 已摇次数 1～6，跟每次的反面数 0～3，初爻在前。0 老阴、1 少阴、2 少阳、3 老阳 |
| 8 宜忌 | 首字节高半字节为宜的数量 4～5，低半字节为忌的数量 3～4。随后依次为宜索引 0～43 与忌索引 0～39，组内不重复 |

[接收校验](main/link.c)通过后才唤醒并短暂[绘图](main/tool_scene.c)。只接受待机状态，拒绝错版、计时、配对和配网期间的写入。收到普通指令、断开或超时会回到正常画面。工具不更新 rev、存档或成长。蓝牙忙时手机优先普通指令，等待中的工具只保留最近一次，超过 1.5 秒或 rev 改变则丢弃。

词表顺序是协议的一部分。将来改动已有索引含义时应升级协议，避免旧板显示错误答案。[字模生成器](../android/tests/MakeToolText.kt)用 Noto Sans SC Medium 2.002 将应用用字转成 16 × 16 点阵，见[字体许可](OFL-1.1.txt)。构建固件可直接使用仓库内生成的头文件。

## 连接自己的 Wi-Fi

在设备热点下打开「网络」，输入 **2.4 GHz、WPA2 个人网络**的名称和密码，点「连接 Wi-Fi」。手机或电脑也切回同一路由器。屏幕出现 `WI-FI OK` 后，在浏览器地址栏输入 `http://` 加屏上显示的 IP 地址，使用同一个 PIN。地址可能随路由器分配而改变。

- 成功获取地址后才保存新网络。下次启动优先连接它。连接中断会尝试恢复，约 20 秒内没拿到地址就回设备热点。
- 在同网网页点「切回热点」会保留已存网络。热点页的「连已存 Wi-Fi」可切回，「忘记已存网络」可移除存储的路由器配置。
- 避免使用隔离设备的访客网络或校园网。若已保存的是自己的手机热点，暂时关闭该热点即可让 C3 超时回到设备热点。网页认证、企业认证与仅 5 GHz 的网络暂不支持。
- 页面经本地 HTTP 通信，使用可信网络。路由器密码只在设备热点模式下提交，成功后保存在设备 NVS，未启用闪存加密。无需把密码、PIN 或配对屏照片发给任何人。共享电脑上用完点「退出」。

## 花园版验收

使用安卓 0.2.5 和昼夜版固件，在「家园」确认两端天空、日月、山色及小屋亮灯一致。对照上方预览，检查分界前渐变、切回前台以及断开重连。换一次精灵、摸一次头，比对爱心旁的数字与花朵。断开后应恢复方屏独立花园。旧版独立花园也可用网页或未开启跟随的客户端验证。

1. 免按键连接后观察五株小芽，空闲约 30 秒等气泡。网页默认打开「互动」，番茄钟在「工具」内。
2. 通过 App 或网页回应邀请，第一次应开一朵花。连续点两次仍只计一次。新一轮邀请到来时，试试另一种回应。
3. 重启后核对花朵、亲密度和互动偏好，确认旧轮数、设置和绑定未丢失。忽略邀请应无惩罚，息屏、配对或专注时不弹出邀请。
4. 使用安卓 0.2.3，回到待机后掷硬币、抽签、摇六爻、抽一个数字，对照手机结果。短按 BOOT 应收起结果且不启动计时。连翻两页应显示最新一页。显示宜忌时等 6 秒切页，再等 6 秒回花园。
5. 若升级后只看到「当前固件未支持工具显示」，先断开重连以重新发现服务，保留原有配对和存档。

## 可选工具与互动

- 默认专注 25 分钟，休息 5 分钟。待机时可调专注 1～90 分钟、休息 1～30 分钟、亮度 10%～100%、自动息屏 0～60 分钟。0 表示不自动息屏。网页或短按按键可唤醒。
- 亲密度和花朵只通过回应主动邀请获得。首次升级保留已解锁外形。[成长规则](../docs/立项与需求.md)
- 待机可摸摸头、打招呼或指定动作。摸头、打招呼分别复用揉脸和偷看的反应。
- 实物验收可将专注、休息各设为 1 分钟。按开始、暂停、继续，关掉网页再打开。确认时间同步、结束只增加一轮，休息结束回到待机。重新上电应保留轮数与设置。测试轮会真实记入专注统计。

## 开发复测

在已启用 C3 工具链的 ESP-IDF 5.5.4 PowerShell 中，从仓库根目录执行。需要完整的 NimBLE 和 C3 蓝牙控制器子模块。使用新的配置文件，避免沿用旧版仅网页配置。当前开发板为 4 MiB Flash，应用分区扩至 2 MiB，保留原 NVS 和应用起始地址。此命令只编译。

```powershell
idf.py -C pet -B "$PWD/pet/build/ble" -D "SDKCONFIG=$PWD/pet/sdkconfig.ble" build
```

在带 GCC 的 PowerShell 中，使用 ESP-IDF 自带的 cJSON 运行主机测试。还可复跑[计时测试](../docs/进度.md#c3-熹仔专注计时与外形初版)和[待机动作测试](../docs/进度.md#c3-熹仔随机待机动作)。

```powershell
$json = "$env:IDF_PATH/components/json/cJSON"
gcc -std=c11 -O2 -Wall -Wextra -Werror -pedantic -Ipet/main "-I$json" pet/main/pet.c pet/main/control.c "$json/cJSON.c" pet/tests/control_test.c -o "$env:TEMP/xizai_control_test.exe"
& "$env:TEMP/xizai_control_test.exe"
gcc -std=c11 -O2 -Wall -Wextra -Werror -pedantic -Ipet/main "-I$json" pet/main/pet.c pet/main/control.c pet/main/link.c "$json/cJSON.c" pet/tests/companion_test.c -o "$env:TEMP/xizai_companion_test.exe"
& "$env:TEMP/xizai_companion_test.exe"
gcc -std=c11 -O2 -Wall -Wextra -Werror -pedantic -Ipet/main "-I$json" pet/main/pet.c pet/main/control.c pet/main/link.c "$json/cJSON.c" pet/tests/link_test.c -o "$env:TEMP/xizai_link_test.exe"
& "$env:TEMP/xizai_link_test.exe"
```

[网页](main/index.html)随应用一起编译。网页带上上次读到的版本号提交操作，[控制层](main/control.c)拒绝过期命令。[网络模块](main/network.c)处理切换和重试，[计时模块](main/pet.c)按本机单调时钟结算，网页只读取状态和发命令。
