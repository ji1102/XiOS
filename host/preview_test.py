"""离线检查 Python 发送、内存串口、固件解析与 LVGL 显示。"""
import unittest

import serial

from monitor import encode_sample
from preview import Screen, loopback


class PreviewTest(unittest.TestCase):
    def test_expiry_and_recovery(self):
        screen = Screen()
        waiting, live, stale = 0, 1, 2
        self.assertEqual(screen.step(b"", 0), (waiting, -1))
        blank = screen.pixels(0)
        self.assertEqual(len(blank), len(b"P6\n320 480\n255\n") + 320 * 480 * 3)
        with serial.serial_for_url("loop://", timeout=0.2) as port:
            frame = loopback(port, encode_sample(0, 100))
            self.assertEqual(frame, b"0.0,100.0\n")
            self.assertEqual(screen.step(frame, 1000), (live, 1000))
            valid = screen.pixels(1000)
            self.assertNotEqual(blank, valid)
            for ms in (2000, 3000, 3999):
                invalid = loopback(port, b"125.0,45.0\n")
                self.assertEqual(screen.step(invalid, ms), (live, 1000))
                self.assertTrue(valid == screen.pixels(ms))
            self.assertEqual(screen.step(b"", 4000), (stale, 1000))
            expired = screen.pixels(4000)
            self.assertNotEqual(expired, valid)
            # 过期时除顶部状态文字外，两个数值和进度条都应恢复为空。
            self.assertTrue(expired[-320*400*3:] == blank[-320*400*3:])
            self.assertEqual(screen.step(frame, 4100), (live, 4100))
            self.assertTrue(screen.pixels(4100) == valid)


if __name__ == "__main__":
    unittest.main()
