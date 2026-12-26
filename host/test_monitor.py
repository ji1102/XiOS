import unittest
from contextlib import closing
from io import StringIO
from unittest.mock import Mock, patch

import monitor


class MonitorTests(unittest.TestCase):
    def check_failure(self, port, factory, written, expected):
        stream = Mock()
        stream.write.return_value = written
        stream.readline.return_value = b"0.0,0.0\n"
        with (patch('sys.argv', ['monitor', '--port', port, '--count', '1']),
              patch('monitor.psutil.cpu_percent', return_value=10),
              patch('monitor.psutil.virtual_memory', return_value=Mock(percent=20)),
              patch.object(monitor.serial, factory, return_value=closing(stream)),
              patch('sys.stdout', new_callable=StringIO) as out,
              patch('sys.stderr', new_callable=StringIO) as err,
              self.assertRaises(SystemExit) as caught):
            monitor.main()
        self.assertEqual(caught.exception.code, 1)
        self.assertEqual(err.getvalue(), f'采集或发送失败，{expected}\n')
        stream.write.assert_called_once_with(b"10.0,20.0\n")
        stream.close.assert_called_once_with()
        self.assertEqual(out.getvalue(), '')

    def test_short_write(self):
        self.check_failure('COM5', 'Serial', 1, '串口写入不完整')

    def test_loopback_mismatch(self):
        self.check_failure('loop://', 'serial_for_url', len(b"10.0,20.0\n"), '串口回环数据不一致')
