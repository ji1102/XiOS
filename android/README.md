# 熹仔安卓测试版 0.1.2

在安卓 8.0 及以上手机上登录私有仓库，打开[安装包](apk/XiZai-v0.1.2.apk)，点 **Download raw file**。也可以从电脑通过 USB 复制到手机安装。可覆盖安装之前的测试版，无需卸载或重新烧录。

## 第一次使用

1. 给熹仔通电，手机打开蓝牙，保留原来的上网方式。打开 App，允许「附近的设备」。安卓 8～11 扫描蓝牙还需要位置权限和定位开关。
2. 进入「设备与设置」。有「系统已配对」的熹仔就直接点设备名，没有时再点「扫描 XIZAI」，保持亮屏，最多等 15 秒。配对列表只表示手机有历史记录。首次配对时在系统弹窗或通知栏的蓝牙配对请求中输入 C3 屏上的六位 `PAIR CODE`。若已有有效配对，App 会直接读取状态。热点密码和网页 PIN 各自独立。
3. 读到设备状态后进入「专注」。先点开始、暂停、继续，关闭 App 约 10 秒再打开，确认倒计时继续。用「取消」结束本次测试，不加光露。
4. 回到待机试试互动。想验证成长时，可把专注和休息各改为 1 分钟，完成后检查轮数只增加一次，再恢复原设置。

计时、累计轮数和设置以 C3 为准。手机每日记录只统计从当天首次同步起观察到的增量，无法还原离线期间每一轮的日期。App 没有联网权限。连接不顺时仍可用[热点网页](../pet/README.md)。

如果提示没收到任何广播，先看手机蓝牙开关和 App 权限。如果收到广播但没找到熹仔，确认已通电、其他设备未占用蓝牙连接。若手机系统中已有配对但 App 未列出设备，开启蓝牙后可点「重连」刷新。连接超时后记录「蓝牙设备」下方的提示，反馈时隐藏配对码、设备地址和密码。

## 开发复测

用 Android Studio 打开 `android` 目录，建议 JDK 17、Gradle 8.9、Android SDK 35。在本机已有 Gradle 时可执行 `gradle :app:assembleDebug`。此路径待复测。现有 APK 用本机 AAPT2、Kotlin 编译器、D8 和 apksig 打包，包名由 `applicationId` 提供。自行编译的签名若不同，覆盖安装会被拒绝。卸载旧版会删除手机本地记录。

在仓库根目录打开 PowerShell，准备好 GCC、ESP-IDF 的 cJSON、Kotlin 和 Java 后运行以下命令。测试通过标准输入输出把 Kotlin 指令交给实际 C 控制层，再让 Kotlin 解析返回的 20 字节状态。它不覆盖无线传输和安卓权限弹窗。

```powershell
$j = "$env:IDF_PATH/components/json/cJSON"
gcc -std=c11 -O2 -Ipet/main "-I$j" pet/main/pet.c pet/main/control.c pet/main/link.c "$j/cJSON.c" android/tests/peer.c -o "$env:TEMP/xizai-peer.exe"
kotlinc android/app/src/main/java/cn/xios/xizai/Protocol.kt android/app/src/main/java/cn/xios/xizai/Discovery.kt android/tests/ProtocolTest.kt -include-runtime -d "$env:TEMP/xizai-test.jar"
java -jar "$env:TEMP/xizai-test.jar" "$env:TEMP/xizai-peer.exe"
```
