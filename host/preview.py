"""在电脑上试运行 XiOS 的接收代码和 LVGL 界面，只用内存串口。"""

import ctypes as ct
from pathlib import Path
import time
import tkinter as tk
from tkinter import messagebox

import psutil
import serial

from monitor import encode_sample


class Screen:
    """单个模拟屏，时间由调用方传入，方便精确测试 3 秒边界。"""

    def __init__(self):
        library = Path(__file__).resolve().parent / "preview_native/build/xios_preview.dll"
        self.lib = ct.CDLL(str(library))
        self.lib.preview_init.restype = None
        self.lib.preview_step.argtypes = [ct.c_char_p, ct.c_size_t, ct.c_int64]
        self.lib.preview_sample_ms.restype = ct.c_int64
        self.lib.preview_rgb.argtypes = [ct.c_int64]
        self.lib.preview_rgb.restype = ct.c_void_p
        self.lib.preview_init()

    def step(self, frame, now_ms):
        state = self.lib.preview_step(frame, len(frame), now_ms)
        return state, self.lib.preview_sample_ms()

    def pixels(self, now_ms):
        address = self.lib.preview_rgb(now_ms)
        return b"P6\n320 480\n255\n" + ct.string_at(address, 320 * 480 * 3)


def loopback(port, frame):
    # 与上板时共用一行 ASCII 消息。预演不打开任何实体 COM 口。
    if port.write(frame) != len(frame):
        raise OSError("模拟串口写入不完整")
    received = port.readline()
    if received != frame:
        raise OSError("模拟串口未完整回传本次读数")
    return received


MODES = ("实时采集", "暂停发送", "异常数据")
HINTS = (
    "打开一个常用程序，观察左侧 CPU 的变化。\n再点「暂停发送」，看读数能保留多久。",
    "暂停前的数字会短暂保留。满 3 秒后，两项\n读数都应消失。点「实时采集」即可恢复。",
    "CPU 为 125%，整组无效。看右上角的发送\n计数还在增加，左侧的旧读数会一直保留吗？",
)
STATES = (("等待首组数据", "#52647b"), ("数据有效", "#007865"), ("数据已过期", "#a05210"))
BG, INK, MUTED, GREEN = "#f5f7fa", "#14253b", "#52647b", "#007865"


class Preview:
    def __init__(self, root, port):
        self.root = root
        self.port = port
        self.screen = Screen()
        self.mode = 0
        self.sent = 0
        self.previous = None
        root.title("XiOS · 熹   /   V0.1 上板预演")
        root.configure(bg=BG)
        root.geometry("760x536")
        root.resizable(False, False)

        self.image = tk.PhotoImage(master=root)
        tk.Label(root, image=self.image, bd=0).place(x=28, y=28, width=320, height=480)
        self.label("串口预演", 27, size=26, bold=True)
        self.label("仅本机  ·  无需接板", 38, color=GREEN, x=602)
        self.label("电脑发送", 94, size=16, bold=True)
        self.counter = self.label("已发送 0 组", 96, x=600)
        self.buttons = []
        for i, name in enumerate(MODES):
            button = tk.Button(root, text=name, font=("Microsoft YaHei UI", -15),
                               relief="flat", bd=0, cursor="hand2", activebackground="#cbede7",
                               command=lambda index=i: self.select(index))
            button.place(x=386 + 118 * i, y=129, width=110, height=40)
            self.buttons.append(button)
            root.bind(str(i + 1), lambda _, index=i: self.select(index))

        self.message = self.label("", 187)
        self.message.configure(font=("Consolas", -23, "bold"))
        self.label("CPU 占用率  /  内存占用率  /  换行符", 226)
        tk.Frame(root, bg="#dbe2eb").place(x=386, y=265, width=346, height=1)
        self.label("屏幕状态", 286, size=16, bold=True)
        self.status = self.label("", 286, size=16, bold=True, x=600)
        self.age = self.label("", 325)
        self.meter = tk.Canvas(root, bg="#dde4ec", highlightthickness=0)
        self.meter.place(x=386, y=357, width=346, height=6)
        self.fill = self.meter.create_rectangle(0, 0, 0, 6, width=0)
        self.label("动手试一试", 401, size=16, bold=True)
        self.hint = self.label("", 439, size=15)
        self.select(0)
        # 非阻塞采样先建立基准，确保第一条发送的 CPU 数据已有一秒的统计窗口。
        psutil.cpu_percent(interval=None)
        self.next_sample = time.monotonic_ns() // 1_000_000 + 1000
        self.tick()

    def label(self, text, y, size=14, color=None, bold=False, x=386):
        widget = tk.Label(self.root, text=text, bg=BG, fg=color or (INK if bold else MUTED),
                          font=("Microsoft YaHei UI", -size, "bold" if bold else "normal"),
                          justify="left", anchor="w", padx=0, pady=0)
        widget.place(x=x, y=y)
        return widget

    def select(self, mode):
        self.mode = mode
        for i, button in enumerate(self.buttons):
            button.configure(bg=INK if mode == i else "#e3eaf1", fg="white" if mode == i else INK)
        self.hint.configure(text=HINTS[mode])
        self.message.configure(text="暂停中" if mode == 1 else "等待采样", fg=MUTED)

    def tick(self):
        now = time.monotonic_ns() // 1_000_000
        frame = b""
        if now >= self.next_sample:
            # 以上一次计划时刻为准，避免窗口刷新开销逐秒累积。休眠后不补发。
            self.next_sample += 1000
            if self.next_sample <= now:
                self.next_sample = now + 1000
            cpu = psutil.cpu_percent(interval=None)
            if self.mode == 0:
                frame = encode_sample(cpu, psutil.virtual_memory().percent)
            elif self.mode == 2:
                # 只在本地生成错误示例，正式采集程序会拒绝这个值。
                frame = b"125.0,45.0\n"
            if frame:
                frame = loopback(self.port, frame)
                self.sent += 1
                self.counter.configure(text=f"已发送 {self.sent} 组")
                self.message.configure(text=frame.decode("ascii").replace("\n", "\\n"),
                                       fg=INK if self.mode == 0 else "#a05210")

        state, stamp = self.screen.step(frame, now)
        name, color = STATES[state]
        if (state, stamp) != self.previous:
            self.image.configure(data=self.screen.pixels(now), format="ppm")
            self.status.configure(text=name, fg=color)
            self.previous = state, stamp
        age = ((now - stamp) // 100) / 10 if stamp >= 0 else 0
        self.age.configure(text=f"距上次有效数据   {age:.1f} 秒   /   满 3 秒过期"
                           if stamp >= 0 else "请先用「实时采集」发送一组有效读数")
        self.meter.coords(self.fill, 0, 0, 346 * min(age / 3, 1), 6)
        self.meter.itemconfigure(self.fill, fill=color)
        remaining = self.next_sample - time.monotonic_ns() // 1_000_000
        self.root.after(max(1, min(100, remaining)), self.tick)


def main():
    root = tk.Tk()
    try:
        with serial.serial_for_url("loop://", baudrate=115200, timeout=0.2, write_timeout=1) as port:
            Preview(root, port)
            root.mainloop()
    except OSError as exc:
        messagebox.showerror("预演启动失败", f"{exc}\n请按 firmware/README.md 检查电脑预演环境。")
        root.destroy()


if __name__ == "__main__":
    main()
