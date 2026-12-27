package cn.xios.xizai

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.*
import android.os.*
import java.util.UUID

@SuppressLint("MissingPermission")
class XizaiLink(private val ctx: Context, private val cb: Listener) {
    interface Listener {
        fun onScanResult(devices: List<ScannedDevice>)
        fun onScanState(scanning: Boolean)
        fun onConnState(state: ConnState, message: String)
        fun onState(state: Protocol.XizaiState)
        fun onCommandError(msg: String)
    }

    enum class ConnState { DISCONNECTED, PAIRING, CONNECTING, CONNECTED }
    data class ScannedDevice(val name: String, val address: String, val rssi: Int, val bonded: Boolean)

    private val main = Handler(Looper.getMainLooper())
    private val prefs = ctx.getSharedPreferences("xizai_prefs", Context.MODE_PRIVATE)
    private val btMgr = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? get() = btMgr.adapter
    private val found = LinkedHashMap<String, ScannedDevice>()

    private var scanner: BluetoothLeScanner? = null
    private var scanning = false
    private var gatt: BluetoothGatt? = null
    private var statusChar: BluetoothGattCharacteristic? = null
    private var cmdChar: BluetoothGattCharacteristic? = null
    private var connGen = 0
    private var busy = false
    private var ready = false
    private var pendingCmd: ByteArray? = null
    private var bondReceiver: BroadcastReceiver? = null
    private var pairingAddr: String? = null

    private val stopScanTask = Runnable { stopScan() }
    private val pollTask = Runnable {
        if (gatt != null && statusChar != null) {
            if (!busy) readStatus()
            schedulePoll()
        }
    }
    private val opTimeoutTask = Runnable { fail("通信超时，请靠近熹仔后重连") }
    private fun fail(message: String) {
        disconnect(clearSaved = false, notify = false)
        cb.onConnState(ConnState.DISCONNECTED, message)
    }
    private val bondTimeoutTask = Runnable {
        if (pairingAddr != null) fail("配对超时，请检查手机通知栏并重试")
    }

    fun savedAddress(): String? = prefs.getString("last_addr", null)
    fun savedName(): String? = prefs.getString("last_name", null)
    fun isBluetoothOn(): Boolean = adapter?.isEnabled == true

    fun startScan() {
        val ad = adapter ?: return cb.onConnState(ConnState.DISCONNECTED, "设备不支持蓝牙")
        if (!ad.isEnabled) return cb.onConnState(ConnState.DISCONNECTED, "请先开启手机蓝牙")
        stopScan()
        found.clear()
        cb.onScanResult(emptyList())
        scanner = ad.bluetoothLeScanner ?: return cb.onCommandError("无法获取蓝牙扫描器")
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid.fromString(Protocol.SERVICE_UUID)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            scanning = true
            cb.onScanState(true)
            scanner?.startScan(listOf(filter), settings, scanCb)
            main.postDelayed(stopScanTask, 10_000L)
        } catch (_: SecurityException) {
            scanning = false
            cb.onScanState(false)
            cb.onCommandError("缺少蓝牙扫描权限")
        }
    }

    fun stopScan() {
        main.removeCallbacks(stopScanTask)
        if (scanning) {
            scanning = false
            try { scanner?.stopScan(scanCb) } catch (_: Exception) {}
            cb.onScanState(false)
        }
    }

    fun connect(address: String, displayName: String? = null) {
        val ad = adapter ?: return cb.onConnState(ConnState.DISCONNECTED, "设备不支持蓝牙")
        if (!ad.isEnabled) return cb.onConnState(ConnState.DISCONNECTED, "请先开启手机蓝牙")
        stopScan()
        disconnect(clearSaved = false, notify = false)
        val dev = try { ad.getRemoteDevice(address) } catch (_: Exception) { null }
            ?: return cb.onConnState(ConnState.DISCONNECTED, "无效设备地址")
        val name = displayName ?: try { dev.name } catch (_: Exception) { null }
        // 先明确走 LE，并确认熹仔服务，再在同一条连接上发起配对。
        openGatt(dev, name)
    }

    fun reconnectSaved() {
        val addr = savedAddress() ?: return
        connect(addr, savedName())
    }

    fun disconnect(clearSaved: Boolean, notify: Boolean = true) {
        stopScan()
        ready = false
        main.removeCallbacks(pollTask)
        main.removeCallbacks(opTimeoutTask)
        main.removeCallbacks(bondTimeoutTask)
        unregisterBond()
        pairingAddr = null
        connGen++
        busy = false
        pendingCmd = null
        statusChar = null
        cmdChar = null
        try { gatt?.disconnect(); gatt?.close() } catch (_: Exception) {}
        gatt = null
        if (clearSaved) prefs.edit().remove("last_addr").remove("last_name").apply()
        if (notify) cb.onConnState(ConnState.DISCONNECTED, if (clearSaved) "已断开，可重新选择设备" else "未连接")
    }

    fun sendCommand(bytes: ByteArray) {
        if (!ready || gatt == null || cmdChar == null) return cb.onCommandError("设备未连接")
        if (busy) {
            if (pendingCmd != null) return cb.onCommandError("请等待上一条操作完成")
            pendingCmd = bytes
            return
        }
        writeCmd(bytes)
    }

    fun release() {
        stopScan()
        disconnect(clearSaved = false, notify = false)
    }

    private fun startPairing(dev: BluetoothDevice) {
        pairingAddr = dev.address
        cb.onConnState(ConnState.PAIRING, "已找到熹仔，请在系统弹窗或通知栏输入 C3 的六位配对码")
        unregisterBond()
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (bondReceiver !== this) return
                if (intent?.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
                val d = getDeviceExtra(intent) ?: return
                if (d.address != pairingAddr) return
                when (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)) {
                    BluetoothDevice.BOND_BONDED -> {
                        main.removeCallbacks(bondTimeoutTask)
                        unregisterBond()
                        pairingAddr = null
                        readStatus()
                    }
                    BluetoothDevice.BOND_NONE -> {
                        fail("系统配对未完成，请重新扫描并核对六位码")
                    }
                }
            }
        }
        bondReceiver = r
        val f = IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(r, f, Context.RECEIVER_EXPORTED) else ctx.registerReceiver(r, f)
        main.postDelayed(bondTimeoutTask, 45_000L)
        when (dev.bondState) {
            BluetoothDevice.BOND_BONDED -> {
                main.removeCallbacks(bondTimeoutTask)
                unregisterBond()
                pairingAddr = null
                readStatus()
            }
            BluetoothDevice.BOND_BONDING -> Unit
            else -> if (!dev.createBond() && dev.bondState == BluetoothDevice.BOND_NONE) {
                fail("系统未能发起配对，请检查蓝牙权限后重试")
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getDeviceExtra(intent: Intent): BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33) {
        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
    } else {
        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
    }

    private fun unregisterBond() {
        bondReceiver?.let { try { ctx.unregisterReceiver(it) } catch (_: Exception) {} }
        bondReceiver = null
    }

    private fun openGatt(dev: BluetoothDevice, label: String?) {
        val gen = ++connGen
        val show = label ?: savedName() ?: dev.address
        cb.onConnState(ConnState.CONNECTING, "正在连接 $show...")
        main.postDelayed(opTimeoutTask, 20_000L)
        gatt = dev.connectGatt(ctx, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                main.post {
                    if (gen != connGen) return@post
                    if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                        cb.onConnState(ConnState.CONNECTING, "蓝牙已连接，正在确认熹仔服务")
                        if (!g.discoverServices()) fail("无法查询熹仔服务，请重连")
                    } else {
                        val pairing = pairingAddr != null
                        disconnect(clearSaved = false, notify = false)
                        cb.onConnState(ConnState.DISCONNECTED, (if (pairing) "配对时断开" else "连接已断开") + " (code=$status)")
                    }
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                main.post {
                    if (gen != connGen) return@post
                    val svc = g.getService(UUID.fromString(Protocol.SERVICE_UUID))
                    statusChar = svc?.getCharacteristic(UUID.fromString(Protocol.CHAR_STATUS_UUID))
                    cmdChar = svc?.getCharacteristic(UUID.fromString(Protocol.CHAR_CMD_UUID))
                    if (status == BluetoothGatt.GATT_SUCCESS && statusChar != null && cmdChar != null) {
                        main.removeCallbacks(opTimeoutTask)
                        if (g.device.bondState == BluetoothDevice.BOND_BONDED) readStatus()
                        else startPairing(g.device)
                    } else {
                        disconnect(clearSaved = false, notify = false)
                        cb.onConnState(ConnState.DISCONNECTED, "未发现熹仔服务")
                    }
                }
            }

            @Suppress("DEPRECATION")
            override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) =
                handleRead(gen, status, c.value)

            override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) =
                handleRead(gen, status, value)

            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                main.post {
                    if (gen != connGen) return@post
                    main.removeCallbacks(opTimeoutTask)
                    busy = false
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        pendingCmd = null
                        cb.onCommandError("指令被拒绝或版本过期 (code=$status)，正在刷新")
                    }
                    readStatus()
                }
            }
        }, BluetoothDevice.TRANSPORT_LE)
        if (gatt == null) fail("蓝牙连接未启动，请重试")
    }

    private fun handleRead(gen: Int, status: Int, value: ByteArray?) {
        main.post {
            if (gen != connGen) return@post
            main.removeCallbacks(opTimeoutTask)
            busy = false
            val state = if (status == BluetoothGatt.GATT_SUCCESS && value != null) Protocol.parseStatus(value) else null
            if (state == null) return@post fail("无法读取熹仔状态，请确认配对后重连 ($status)")
            if (!ready) {
                val dev = gatt?.device ?: return@post
                val name = dev.name ?: "熹仔"
                prefs.edit().putString("last_addr", dev.address).putString("last_name", name).apply()
                ready = true
                cb.onConnState(ConnState.CONNECTED, "已连接 $name")
                schedulePoll()
            }
            cb.onState(state)
            val next = pendingCmd
            pendingCmd = null
            if (next != null) {
                if (Protocol.matchesRevision(next, state.rev)) writeCmd(next)
                else cb.onCommandError("设备状态已更新，请重新操作")
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun readStatus() {
        val g = gatt ?: return
        val c = statusChar ?: return
        if (busy) return
        busy = true
        main.postDelayed(opTimeoutTask, if (ready) 5_000L else 15_000L)
        if (!g.readCharacteristic(c)) fail("读取未启动，请重连")
    }

    @Suppress("DEPRECATION")
    private fun writeCmd(bytes: ByteArray) {
        val g = gatt ?: return
        val c = cmdChar ?: return
        busy = true
        main.postDelayed(opTimeoutTask, 5_000L)
        val ok = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
        } else {
            c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            c.value = bytes
            g.writeCharacteristic(c)
        }
        if (!ok) {
            main.removeCallbacks(opTimeoutTask)
            busy = false
            cb.onCommandError("发送失败，请稍后重试")
        }
    }

    private fun schedulePoll() {
        main.removeCallbacks(pollTask)
        main.postDelayed(pollTask, 1_000L)
    }

    private val scanCb = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (!scanning) return
            val dev = result.device
            val name = result.scanRecord?.deviceName ?: try { dev.name } catch (_: Exception) { null } ?: "XIZAI"
            found[dev.address] = ScannedDevice(name, dev.address, result.rssi, dev.bondState == BluetoothDevice.BOND_BONDED)
            if (scanning) cb.onScanResult(found.values.toList())
        }

        override fun onScanFailed(errorCode: Int) {
            main.post {
                scanning = false
                cb.onScanState(false)
                cb.onCommandError("扫描失败 (code=$errorCode)")
            }
        }
    }
}
