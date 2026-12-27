"""只编译两个独立配置。即使分区检查失败，也报告已生成的镜像大小。"""
import os
from pathlib import Path
import subprocess
import sys
import tempfile

PET = Path(__file__).resolve().parents[1]
LIMIT = 1024 * 1024


def compare(idf, root):
    sizes = {}
    ok = True
    for mode in ("web", "probe"):
        out = root / mode
        out.mkdir()
        cfg = out / "sdkconfig"
        defaults = "sdkconfig.defaults"
        if mode == "probe":
            defaults += ";probe/defaults"
        result = subprocess.run(
            [sys.executable, str(idf / "tools/idf.py"), "-B", str(out),
             "-D", f"SDKCONFIG={cfg.as_posix()}", "-D", f"SDKCONFIG_DEFAULTS={defaults}",
             "build"], cwd=PET, check=False)
        image = out / "xizai.bin"
        if image.is_file():
            size = image.stat().st_size
            sizes[mode] = size
            print(f"{mode}: {size} bytes, 1 MiB margin {LIMIT-size:+d}", flush=True)
        lines = set(cfg.read_text(encoding="utf-8").splitlines()) if cfg.exists() else set()
        required = {"CONFIG_IDF_TARGET_ESP32C3=y", "CONFIG_PARTITION_TABLE_SINGLE_APP=y",
                    "CONFIG_ESPTOOLPY_FLASHSIZE_4MB=y"}
        if mode == "probe":
            required.update((PET / "probe/defaults").read_text().splitlines())
        if (result.returncode or sizes.get(mode, 0) not in range(1, LIMIT+1)
                or required - lines or (mode == "web" and "CONFIG_BT_ENABLED=y" in lines)):
            print(f"{mode} 构建或配置检查失败，缺少 {sorted(required-lines)}")
            ok = False
    if len(sizes) == 2:
        print(f"probe - web = {sizes['probe']-sizes['web']:+d} bytes")
    return 0 if ok else 1


if __name__ == "__main__":
    idf = Path(os.environ.get("IDF_PATH", "")).resolve()
    if not (idf / "tools/idf.py").is_file():
        sys.exit("请先启用 ESP-IDF 5.5.4 终端，缺少 IDF_PATH/tools/idf.py")
    if not (idf / "components/bt/host/nimble/nimble/nimble/host/src/ble_hs.c").is_file():
        sys.exit("缺少 NimBLE 源码，请在 ESP-IDF 仓库同步 components/bt/host/nimble/nimble 子模块")
    base = PET / "build"
    base.mkdir(exist_ok=True)
    folder = Path(tempfile.mkdtemp(prefix="compare-", dir=base))
    print(folder, flush=True)
    sys.exit(compare(idf, folder))
