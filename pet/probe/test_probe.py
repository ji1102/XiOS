"""用最小替身驱动真实探针 C 函数。没有模拟无线电或 SDK ABI。"""
from pathlib import Path
import subprocess
import tempfile

main = Path(__file__).resolve().parents[1] / "main"
with tempfile.TemporaryDirectory() as tmp:
    root = Path(tmp)
    for name in ("esp_heap_caps.h", "esp_log.h", "host/ble_hs.h", "host/util/util.h",
                 "nimble/nimble_port.h", "nimble/nimble_port_freertos.h"):
        header = root / name
        header.parent.mkdir(parents=True, exist_ok=True)
        header.touch()
    exe = root / "probe_test.exe"
    subprocess.run(["gcc", "-std=c11", "-Wall", "-Wextra", "-Werror", "-pedantic",
                    "-I", tmp, "-I", str(main), str(Path(__file__).with_name("probe_test.c")),
                    "-o", str(exe)], check=True)
    subprocess.run([str(exe)], check=True)
