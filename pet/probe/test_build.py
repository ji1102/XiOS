"""模拟 idf.py 输出，验证构建入口，不依赖开发板。"""
from pathlib import Path
from tempfile import TemporaryDirectory
import os
import shutil
import subprocess
import sys
import unittest

FAKE = """
from pathlib import Path
import os, sys
out = Path(sys.argv[2])
assert sys.argv[1] == '-B' and sys.argv[-1] == 'build'
assert sys.argv[4] == 'SDKCONFIG=' + (out/'sdkconfig').as_posix()
probe = out.name == 'probe'
assert sys.argv[6] == 'SDKCONFIG_DEFAULTS=sdkconfig.defaults' + (';probe/defaults' if probe else '')
cfg = 'CONFIG_IDF_TARGET_ESP32C3=y\\nCONFIG_PARTITION_TABLE_SINGLE_APP=y\\nCONFIG_ESPTOOLPY_FLASHSIZE_4MB=y\\n'
if probe and os.environ['CASE'] != 'ignored':
    cfg += Path('probe/defaults').read_text()
(out/'sdkconfig').write_text(cfg)
with (out/'xizai.bin').open('wb') as f:
    f.truncate(int(os.environ['SIZE']) if probe else 856176)
sys.exit(int(probe and os.environ['CASE'] == 'failed'))
"""


class BuildTest(unittest.TestCase):
    def test_entry(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            shutil.copytree(Path(__file__).parent, root / "probe")
            for source in ('tools/idf.py', 'components/bt/host/nimble/nimble/nimble/host/src/ble_hs.c'):
                path = root / source
                path.parent.mkdir(parents=True)
                path.write_text(FAKE)
            for case, size, code in [('fits', 1048576, 0), ('overflow', 1048577, 1),
                                     ('ignored', 950000, 1), ('failed', 950000, 1)]:
                with self.subTest(case=case):
                    result = subprocess.run(
                        [sys.executable, str(root / 'probe/build.py')],
                        env=dict(os.environ, IDF_PATH=tmp, CASE=case, SIZE=str(size)),
                        capture_output=True, text=True, check=False)
                    self.assertEqual(result.returncode, code, result)
                    self.assertIn(f"probe - web = {size-856176:+d}", result.stdout)


if __name__ == '__main__':
    unittest.main()
