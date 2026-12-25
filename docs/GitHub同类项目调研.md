# XiOS 的 GitHub 同类项目调研

2026-12-25 · 选取 7 个同类或相邻项目和 1 个候选板官方示例。按与学习任务的相关性排序。文件链接固定到本次查阅的提交，项目主页指向最新版本。本次只阅读公开文档和源码，未编译、烧录或测试实物。

## 样机跑通后优先阅读的三个项目

| 项目 | 和 XiOS 的共同点 | 建议先看 | 先放下的部分 |
| --- | --- | --- | --- |
| [ChongyangMo/TouchScreen](https://github.com/ChongyangMo/TouchScreen) | 中文注释，电脑用 Python 采集，ESP32-S3 通过 USB 接收 | [初始化和采样](https://github.com/ChongyangMo/TouchScreen/blob/a669bba6edbc53353f2f97d7ce86b2223c550a0a/pc/pc_monitor.py#L54-L95)、[发送和重连](https://github.com/ChongyangMo/TouchScreen/blob/a669bba6edbc53353f2f97d7ce86b2223c550a0a/pc/pc_monitor.py#L100-L112) | 使用独立串口屏，屏幕接线和绘图指令不适用于候选一体板 |
| [Jboling/ESP32-PC-Monitor-Display](https://github.com/Jboling/ESP32-PC-Monitor-Display) | 电脑按行发送 JSON，接收端更新 LVGL 界面，并检查 3 秒超时 | [发送循环](https://github.com/Jboling/ESP32-PC-Monitor-Display/blob/75fed1bf60d567fa14787ded82fc223dca3cf3b9/pc-agent/agent.py#L268-L285)、[接收循环](https://github.com/Jboling/ESP32-PC-Monitor-Display/blob/75fed1bf60d567fa14787ded82fc223dca3cf3b9/firmware/src/main.cpp#L75-L99) | 使用 Arduino 和微雪 3.49 英寸触摸板，固件不能直接套到另一款板上 |
| [ArchiINT/esp_pc_task_manager](https://github.com/ArchiINT/esp_pc_task_manager) | Python、ESP-IDF、C、ESP32-S3、2.8 英寸 ST7789 屏，技术路线最接近 | [不接板也能采样](https://github.com/ArchiINT/esp_pc_task_manager/blob/f172dbba849172a035e0008a4433925f44c5bb68/host/pcmon_agent.py#L37-L61)、[固件入口](https://github.com/ArchiINT/esp_pc_task_manager/blob/f172dbba849172a035e0008a4433925f44c5bb68/main/app_main.c#L33-L42)、[独立解析模块](https://github.com/ArchiINT/esp_pc_task_manager/blob/f172dbba849172a035e0008a4433925f44c5bb68/components/pcmon_proto/pcmon_proto.c#L1-L10) | 使用分立屏、二进制协议和可选蓝牙。初期只学习模块划分，保留易读的文本消息 |

**第一次阅读只看一个文件即可。** 打开 TouchScreen 的采样部分，先找出哪两行读到 CPU 和内存，再看这些数字何时被写入串口。能画出“电脑采集 → 发送一行 → 设备判断 → 屏幕刷新”就达到了第一轮阅读目标。

## 对首版设计的三个影响

### 1. 区分第一次采样和真实的 0%

TouchScreen 在进入循环前先读取一次 CPU 使用率。[采样初始化](https://github.com/ChongyangMo/TouchScreen/blob/a669bba6edbc53353f2f97d7ce86b2223c550a0a/pc/pc_monitor.py#L54-L63)。根据 [psutil 文档](https://psutil.readthedocs.io/stable/index.html#psutil.cpu_percent)，非阻塞模式首次返回的 0 没有统计意义。XiOS 若使用这种模式，首次调用只建立基准。之后测到的 0% 是有效读数，不能一律过滤。

### 2. 分清串口有消息和指标有更新

Jboling 的实现中，JSON 解析成功后，缺失的字段沿用旧值，同时更新接收时间。超时后会改变连接提示，界面仍会刷新原有的数值。见[字段处理](https://github.com/Jboling/ESP32-PC-Monitor-Display/blob/75fed1bf60d567fa14787ded82fc223dca3cf3b9/firmware/src/main.cpp#L34-L54)及[状态和数值显示](https://github.com/Jboling/ESP32-PC-Monitor-Display/blob/75fed1bf60d567fa14787ded82fc223dca3cf3b9/firmware/src/stats_ui.c#L118-L141)。ArchiINT 的实现则让设备信息和心跳等消息也能更新通信时间。见[通信计时](https://github.com/ArchiINT/esp_pc_task_manager/blob/f172dbba849172a035e0008a4433925f44c5bb68/components/pcmon_link/pcmon_link.c#L52-L132)。

这些设计适合不同的通信目标。XiOS 首版要求 CPU 和内存来自同一组采样，只有两项都完整、有效才刷新数据时间。串口即使一直有消息，指标仍可能过期。

| 时间 | 测试输入 | XiOS 预期显示 |
| --- | --- | --- |
| 启动时 | 尚无有效读数 | 等待数据，两个占位符 |
| 第 0 秒 | CPU 18%，内存 45% | 正常，18% 和 45% |
| 第 2 秒 | 只收到 CPU 85% | 保留 18% 和 45%，不拼成 85% 和 45% |
| 第 3 秒 | 仍无完整数据 | 进入过期状态，最迟在第 4 秒用占位符替换数字 |
| 第 5 秒 | CPU 0%，内存 44% | 恢复正常，0% 和 44% |

### 3. 优先在实体屏上跑通

V0.1 先用出厂程序检查屏幕，再让电脑发送真实读数到实体设备。遇到画面不更新时，按采集、传输、校验、绘制的顺序逐步检查。上表用于后续故障复现，可按需使用电脑模拟。

## 候选板与后续版本

| 参考 | 已查阅的内容 | 对 XiOS 的用途 |
| --- | --- | --- |
| [微雪 ESP32-S3-LCD-2.8](https://github.com/waveshareteam/ESP32-S3-LCD-2.8/blob/da25c9420dbd0be8c6a05fc156b87316efd8c370/README_ZH.md) | 官方板级例程，标注 ESP-IDF v5.3.2，附[中文测试步骤](https://github.com/waveshareteam/ESP32-S3-LCD-2.8/blob/da25c9420dbd0be8c6a05fc156b87316efd8c370/examples/esp-idf/ESP32-S3-LCD-2.8-Test/README_ZH.md) | 若选定 SKU 30223，先用厂家示例验证板子和屏幕，再排查 XiOS 固件。厂商列出的版本仅是示例基线 |
| [jboucly/desk-monitor](https://github.com/jboucly/desk-monitor) | [共用的核心模块](https://github.com/jboucly/desk-monitor/blob/4f92e31ec11ff3f9d0e927f1da6c3bb29aacfb87/firmware/core/CMakeLists.txt)同时供 ESP-IDF 和[电脑模拟器](https://github.com/jboucly/desk-monitor/blob/4f92e31ec11ff3f9d0e927f1da6c3bb29aacfb87/firmware/sim/CMakeLists.txt#L47-L59)构建 | 界面复杂后再考虑复用界面代码。先让电脑与实物共用一组测试输入和预期结果 |
| [WanYiFeng/box3-pc-monitor](https://github.com/WanYiFeng/box3-pc-monitor) | 中文项目，涵盖电脑监控、语音交互和显示器夹具。[电脑端](https://github.com/WanYiFeng/box3-pc-monitor/blob/f9ee0855c435da33b3cab6aa1b84e4379cbc907c/pc/pcmon.py#L1-L17)与[固件端](https://github.com/WanYiFeng/box3-pc-monitor/blob/f9ee0855c435da33b3cab6aa1b84e4379cbc907c/firmware/main/main.c#L1-L16)约定 USB 和 Wi-Fi 使用同一套消息 | 和 XiOS 长期形态最相近。V2 增加无线连接时尽量沿用已验收的数据格式，V1 暂不做双通道 |
| [78/xiaozhi-esp32](https://github.com/78/xiaozhi-esp32/blob/275a70764fb24fb7c9bd0e2aee5112d51a313902/README_zh.md) | [自定义开发板指南](https://github.com/78/xiaozhi-esp32/blob/275a70764fb24fb7c9bd0e2aee5112d51a313902/docs/custom-board_zh.md#L12-L42)分列音频、引脚和显示配置。查阅版本要求 ESP-IDF 6.0.1 或以上 | V3 先核对麦克风、扬声器和软件版本。不可假定 V1 板卡及示例环境能直接运行语音助手 |
| [chaos-cl/t-display-s3-dual-screen](https://github.com/chaos-cl/t-display-s3-dual-screen) | 中文双屏监控项目，同时记录[Windows 采集方案](https://github.com/chaos-cl/t-display-s3-dual-screen/blob/d8b63e99fb04ef70c810cebd10162e8e0b331a47/pc/README.md)和[结构设计与装配资料](https://github.com/chaos-cl/t-display-s3-dual-screen/blob/d8b63e99fb04ef70c810cebd10162e8e0b331a47/README.md#L121-L133) | V4 参考其图纸、外壳、走线与装配说明的组织方式。首版保留一块屏 |

## 调研边界

结论基于公开文件的静态阅读。没有验证第三方项目的构建结果、实物效果或对 XiOS 的兼容性。方案只借鉴设计思路，未引入第三方代码或素材。如后续需要复用，再按具体文件核对许可与署名要求。
