"""采集 Windows 电脑负载，预览或通过串口发送给 XiOS。"""

import argparse
from contextlib import nullcontext

import psutil
import serial


def encode_sample(cpu, memory):
    if not (0 <= cpu <= 100 and 0 <= memory <= 100):
        raise ValueError("占用率应在 0 到 100 之间")
    return f"{cpu:.1f},{memory:.1f}\n".encode("ascii")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", help="例如 COM5，或用 loop:// 自测。默认只预览")
    parser.add_argument("--count", type=int, default=0, help="采样次数，0 表示持续运行")
    args = parser.parse_args()
    if args.count < 0:
        parser.error("采样次数不能为负数")

    loopback = args.port == "loop://"
    open_port = serial.serial_for_url if loopback else serial.Serial
    try:
        port = open_port(args.port, 115200, timeout=1, write_timeout=1) if args.port else nullcontext()
        with port as stream:
            sent = 0
            while not args.count or sent < args.count:
                # 阻塞采样一秒，得到这一秒内的平均 CPU 占用率。
                cpu = psutil.cpu_percent(interval=1)
                frame = encode_sample(cpu, psutil.virtual_memory().percent)
                if stream is not None:
                    if stream.write(frame) != len(frame):
                        raise OSError("串口写入不完整")
                    if loopback and stream.readline() != frame:
                        raise OSError("串口回环数据不一致")
                print(frame.decode("ascii"), end="", flush=True)
                sent += 1
    except KeyboardInterrupt:
        return
    except (OSError, ValueError, psutil.Error) as error:
        parser.exit(1, f"采集或发送失败，{error}\n")


if __name__ == "__main__":
    main()
