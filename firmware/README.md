# XiOS V0.1 固件

适配微雪 ESP32-S3-Touch-LCD-3.5-C（SKU 30934，SPI）。本机编译已通过，尚未实机验证。不要给 3.5B 或缺少 S3 的型号烧录。

## 先看懂一条消息

[电脑程序](../host/monitor.py)每秒发一行。以 `35.2,64.5\n` 为例，末尾是一个 LF 字节。接收端用整数 352、645 表示两个百分数，显示时再放回小数点。

1. [app_main.c](main/app_main.c) 使用 ESP32-S3 的[原生 USB 串行接口](https://docs.espressif.com/projects/esp-idf/zh_CN/v5.5.4/esp32s3/api-guides/usb-serial-jtag-console.html)接收字节。一次读取可能只有半行，也可能收到多行。
2. [monitor.c](main/monitor.c) 等 LF 到达后才检查两项数据。每项在 0.0 到 100.0 之间，保留一位小数。新字节与上批间隔达到 1 秒时丢弃上一批未完成的行。
3. [dashboard.c](main/dashboard.c) 用 LVGL 更新屏幕。没有完整数据时显示 WAITING，正常时显示 LIVE，距上次有效数据满 3 秒显示 STALE 并清空两项数值。有效数据恢复后自动回到 LIVE。

例如，第 0 秒收到完整数据，第 2 秒只收到 `85.0\n`。第 3 秒仍应过期，因为没有新的内存读数。可以在[测试](tests/monitor_test.c)中找到对应断言。

## 本机复测

在已能运行 GCC 的 PowerShell 中，从仓库根目录执行。前两行只需要 C 编译器。后两行需先按[电脑端步骤](../README.md#在-windows-上试跑-v01)装好依赖。

```powershell
gcc -std=c11 -Wall -Wextra -Werror -Ifirmware/main firmware/main/monitor.c firmware/tests/monitor_test.c -o .\monitor_test.exe
.\monitor_test.exe
$samples = .\.venv\Scripts\python.exe host/monitor.py --port loop:// --count 2
if ($LASTEXITCODE -eq 0 -and $samples.Count -eq 2) { .\monitor_test.exe @samples }
```

最后应有两行 `USB frame OK` 和一行 `monitor tests passed`。这里通过命令行传递回环后的两条读数，不能验证物理 USB 链路。

## 编译

本机已准备好独立的工具目录，仓库根目录运行 `python .local/esp.py build` 可直接重编。此快捷入口只在当前电脑上可用。

换电脑时，先准备 Git 和 ESP-IDF v5.5.4。在已启用 ESP-IDF 的终端中，从仓库根目录首次执行以下命令。微雪驱动使用[官方 LVGL 示例](https://github.com/waveshareteam/ESP32-S3-Touch-LCD-3.5/tree/c7dc9f7877ae7533a2a2d71d1ad37fb1d87d01e6/examples/esp-idf/02_lvgl_example)对应的固定提交，保留原仓库许可证。

```powershell
git clone --filter=blob:none --sparse --no-checkout https://github.com/waveshareteam/ESP32-S3-Touch-LCD-3.5.git firmware/vendor
git -C firmware/vendor sparse-checkout set examples/esp-idf/02_lvgl_example
git -C firmware/vendor checkout --detach c7dc9f7877ae7533a2a2d71d1ad37fb1d87d01e6
idf.py -C firmware set-target esp32s3
idf.py -C firmware build
```

后续只需最后一行。首次构建会联网下载锁定版本的组件。屏幕和电源初始化见 [board.cpp](main/board.cpp)，首版不启用摄像头、触摸、麦克风或联网。

## 到货后上板

1. 核对型号，用能传数据的 USB 线直连电脑。先按[出厂说明](https://docs.waveshare.net/ESP32-S3-Touch-LCD-3.5/Instructions-For-Use/)验证画面、触摸和设备管理器中的 COM 口。记录板卡版本，确认已取得对应的出厂恢复固件和恢复步骤。未确认时保留出厂程序。
2. 确定要覆盖出厂程序后，关闭串口监视器和采集程序。以下命令中的 COM5 都要换成实际端口。用本机快捷入口执行 `python .local/esp.py -p COM5 flash`。标准 ESP-IDF 终端使用 `idf.py -C firmware -p COM5 flash`。二选一。烧录包含引导程序、分区表和应用。
3. 重启后检查端口，确认显示 WAITING。运行 `.\.venv\Scripts\python.exe host/monitor.py --port COM5`，检查两项占用率。打开和关闭常用程序，和任务管理器同框观察至少一分钟，记录变化趋势。采样时刻可能不同，无需逐帧完全相同。
4. 额外测试时保持供电，按 Ctrl+C 停止发送，确认 3～4 秒后出现 STALE，再启动采集看能否恢复。连续一小时和三轮恢复留给 V1.0 验收。
