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
        fun onScanState(scanning: Boolean, message: String)
        fun onConnState(state: ConnState, message: String)
        fun onState(state: Protocol.XizaiState)
        fun onGarden(supported: Boolean, garden: Protocol.Garden?)
        fun onCommandError(msg: String)
        fun onToolError()
    }

    enum class ConnState { DISCONNECTED, PAIRING, CONNECTING, CONNECTED }
    data class ScannedDevice(val name: String, val address: String, val rssi: Int?, val bonded: Boolean)

    private val main = Handler(Looper.getMainLooper())
    private val prefs = ctx.getSharedPreferences("xizai_prefs", Context.MODE_PRIVATE)
    private val btMgr = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = btMgr?.adapter
    private val found = LinkedHashMap<String, ScannedDevice>()

    private var scanner: BluetoothLeScanner? = null
    private var activeScan: ScanCallback? = null
    private val serviceId = ParcelUuid.fromString(Protocol.SERVICE_UUID)
    private var sawAny = false
    private var gatt: BluetoothGatt? = null
    private var statusChar: BluetoothGattCharacteristic? = null
    private var cmdChar: BluetoothGattCharacteristic? = null
    private var gardenChar: BluetoothGattCharacteristic? = null
    private var toolChar: BluetoothGattCharacteristic? = null
    internal val supportsTools get() = ready && toolChar != null
    private var pendingTool: ByteArray? = null
    private var pendingMirror: ByteArray? = null
    private var pendingClock: Mirror? = null
    private var actionUntil = 0L
    private var writingMirror: ByteArray? = null
    internal var legacyMirror = false
        private set
    internal var rejectedMirror = false
        private set
    internal var mirroring = false
        private set
    private var toolDeadline = 0L
    private var revision: Long? = null
    private var connGen = 0
    private var busy = false
    private var ready = false
    private var pendingCmd: ByteArray? = null
    private var bondReceiver: BroadcastReceiver? = null
    private var pairingAddr: String? = null
    private var waitingForBond = false

    private val stopScanTask = Runnable {
        val live = found.values.count { it.rssi != null }
        stopScan(Discovery.summary(sawAny, live, found.size - live))
    }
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
        if (waitingForBond) {
            val msg = when (gatt?.device?.bondState) {
                BluetoothDevice.BOND_BONDING -> "系统配对超时，请检查蓝牙配对通知和 C3 屏幕"
                BluetoothDevice.BOND_BONDED -> "系统已配对，但加密状态读取超时"
                else -> "未收到系统配对请求，请确认 C3 固件和手机蓝牙状态"
            }
            fail(msg)
        }
    }

    fun savedAddress(): String? = prefs.getString("last_addr", null)
    fun savedName(): String? = prefs.getString("last_name", null)
    fun isBluetoothOn(): Boolean = adapter?.isEnabled == true

    private fun listPaired(ad: BluetoothAdapter) {
        found.clear()
        cb.onScanResult(emptyList())
        for (dev in ad.bondedDevices) {
            val name = dev.name ?: continue
            if (Discovery.pairedName(name))
                found[dev.address] = ScannedDevice(name, dev.address, null, true)
        }
        if (found.isNotEmpty()) cb.onScanResult(found.values.toList())
    }

    fun startScan() {
        val ad = adapter ?: return cb.onConnState(ConnState.DISCONNECTED, "设备不支持蓝牙")
        if (!ad.isEnabled) return cb.onConnState(ConnState.DISCONNECTED, "请先开启手机蓝牙")
        stopScan()
        sawAny = false
        val callback = newScanCallback()
        activeScan = callback
        try {
            listPaired(ad)
            if (Build.VERSION.SDK_INT < 31 && !locationEnabled())
                return stopScan("请先开启手机定位开关再扫描，或点下方已配对设备")
            val le = ad.bluetoothLeScanner ?: return stopScan("蓝牙扫描器不可用，请重新打开手机蓝牙")
            scanner = le
            cb.onScanState(true, "正在搜索熹仔，请保持亮屏，最多 15 秒")
            val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
            // 只在前台短时接收，在应用内匹配，不保存其他设备的信息。
            le.startScan(null, settings, callback)
            main.postDelayed(stopScanTask, 15_000L)
        } catch (_: SecurityException) {
            stopScan("蓝牙权限不足，请在手机设置中允许熹仔使用附近的设备")
        } catch (_: IllegalStateException) {
            stopScan("蓝牙扫描未启动，请确认蓝牙已开启")
        }
    }

    @Suppress("DEPRECATION")
    private fun locationEnabled(): Boolean {
        if (Build.VERSION.SDK_INT >= 28)
            return ctx.getSystemService(android.location.LocationManager::class.java)?.isLocationEnabled == true
        return android.provider.Settings.Secure.getInt(ctx.contentResolver,
            android.provider.Settings.Secure.LOCATION_MODE, 0) != 0
    }

    fun stopScan(message: String = "") {
        main.removeCallbacks(stopScanTask)
        val callback = activeScan ?: return
        activeScan = null
        try { scanner?.stopScan(callback) } catch (_: Exception) {}
        scanner = null
        cb.onScanState(false, message)
    }

    fun connect(address: String, displayName: String? = null) {
        val ad = adapter ?: return cb.onConnState(ConnState.DISCONNECTED, "设备不支持蓝牙")
        if (!ad.isEnabled) return cb.onConnState(ConnState.DISCONNECTED, "请先开启手机蓝牙")
        stopScan()
        disconnect(clearSaved = false, notify = false)
        val dev = try { ad.getRemoteDevice(address) } catch (_: Exception) { null }
            ?: return cb.onConnState(ConnState.DISCONNECTED, "无效设备地址")
        val name = displayName ?: try { dev.name } catch (_: Exception) { null }
        // C3 在连接后即可请求加密，必须先监听绑定状态，避免漏掉早到的广播。
        observeBond(dev)
        openGatt(dev, name)
    }

    fun reconnectSaved() {
        if (ready && gatt != null) {
            if (!busy) readStatus()
            return
        }
        if (pairingAddr != null || (gatt != null && !ready)) return
        val addr = savedAddress()
        if (addr != null) return connect(addr, savedName())
        val ad = adapter ?: return cb.onScanState(false, "手机不支持蓝牙")
        stopScan()
        try {
            if (!ad.isEnabled) return cb.onScanState(false, "请开启手机蓝牙后点重连")
            listPaired(ad)
            cb.onScanState(false, if (found.isEmpty()) "请点「扫描 XIZAI」查找熹仔"
                else "点击下方「系统已配对」的设备直连，无需扫描")
        } catch (_: SecurityException) {
            cb.onScanState(false, "请允许熹仔访问附近的设备")
        }
    }

    fun disconnect(clearSaved: Boolean, notify: Boolean = true) {
        stopScan()
        ready = false
        main.removeCallbacks(pollTask)
        main.removeCallbacks(opTimeoutTask)
        main.removeCallbacks(bondTimeoutTask)
        unregisterBond()
        pairingAddr = null
        waitingForBond = false
        connGen++
        busy = false
        pendingCmd = null
        statusChar = null
        cmdChar = null
        gardenChar = null
        toolChar = null
        pendingTool = null
        pendingMirror = null
        pendingClock = null
        actionUntil = 0L
        writingMirror = null
        legacyMirror = false
        rejectedMirror = false
        mirroring = false
        revision = null
        try { gatt?.disconnect(); gatt?.close() } catch (_: Exception) {}
        gatt = null
        if (clearSaved) prefs.edit().remove("last_addr").remove("last_name").apply()
        if (notify) cb.onConnState(ConnState.DISCONNECTED, if (clearSaved) "已断开，可重新选择设备" else "未连接")
    }

    fun sendCommand(bytes: ByteArray) {
        pendingTool = null
        if (!ready || gatt == null || cmdChar == null) return cb.onCommandError("设备未连接")
        if (busy) {
            if (pendingCmd != null) return cb.onCommandError("请等待上一条操作完成")
            pendingCmd = bytes
            return
        }
        writeCmd(bytes)
    }

    // 工具不参与普通命令队列。快速连点只保留最后一次，离线、过期不补发。
    internal fun sendTool(result: ToolResult, rev: Long) {
        val target = toolChar ?: return
        if (!ready || revision != rev || pendingCmd != null) return
        val bytes = result.encode(rev)
        if (busy) {
            pendingTool = bytes
            toolDeadline = SystemClock.elapsedRealtime() + 1500
        } else writeCmd(bytes, target)
    }

    internal fun sendMirror(frame: ByteArray) {
        if (!supportsTools || rejectedMirror) return
        pendingMirror = frame
        pendingClock = null
        scheduleMirror()
    }

    internal fun syncClock(pet: Mirror) {
        // 待发的动作已携带时间，校时不能覆盖动作或它的唤醒标志。
        if (!supportsTools || legacyMirror || rejectedMirror || pendingMirror != null) return
        pendingClock = pet
        scheduleMirror()
    }

    private fun scheduleMirror() {
        // onState 也会触发首帧。等待当前读回调跑完，不并发发起 GATT 请求。
        val gen = connGen
        main.post {
            if (gen == connGen && !busy && (pendingMirror != null || pendingClock != null))
                revision?.let { dispatchPending(it) }
        }
    }

    fun release() {
        stopScan()
        disconnect(clearSaved = false, notify = false)
    }

    private fun waitForBond() {
        if (waitingForBond) return
        waitingForBond = true
        main.removeCallbacks(opTimeoutTask)
        main.postDelayed(bondTimeoutTask, 45_000L)
        cb.onConnState(ConnState.PAIRING, "系统正在配对，请查看蓝牙通知，并输入 C3 显示的六位码")
    }

    private fun observeBond(dev: BluetoothDevice) {
        pairingAddr = dev.address
        unregisterBond()
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (bondReceiver !== this) return
                if (intent?.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
                val d = getDeviceExtra(intent) ?: return
                if (d.address != pairingAddr) return
                when (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)) {
                    BluetoothDevice.BOND_BONDING -> waitForBond()
                    BluetoothDevice.BOND_BONDED -> {
                        main.removeCallbacks(bondTimeoutTask)
                        waitingForBond = false
                        cb.onConnState(ConnState.CONNECTING, "系统已配对，正在确认加密连接")
                        main.removeCallbacks(opTimeoutTask)
                        if (statusChar == null || busy) main.postDelayed(opTimeoutTask, 15_000L)
                        else readStatus()
                    }
                    BluetoothDevice.BOND_NONE -> {
                        if (intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, -1) == BluetoothDevice.BOND_BONDING)
                            fail("系统配对未完成，请核对六位码和手机蓝牙通知")
                    }
                }
            }
        }
        bondReceiver = r
        val f = IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(r, f, Context.RECEIVER_EXPORTED) else ctx.registerReceiver(r, f)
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
                        if (!waitingForBond) cb.onConnState(ConnState.CONNECTING, "蓝牙已连接，正在确认熹仔服务")
                        if (!g.discoverServices()) fail("无法查询熹仔服务，请重连")
                    } else {
                        val pairing = waitingForBond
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
                    gardenChar = svc?.getCharacteristic(UUID.fromString(Protocol.CHAR_GARDEN_UUID))
                    toolChar = svc?.getCharacteristic(UUID.fromString(Protocol.CHAR_TOOL_UUID))
                        ?.takeIf { it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0 }
                    if (status == BluetoothGatt.GATT_SUCCESS && statusChar != null && cmdChar != null) {
                        main.removeCallbacks(opTimeoutTask)
                        // 已在配对就等完成事件，否则只读受保护状态，不并发显式发起第二次配对。
                        if (g.device.bondState == BluetoothDevice.BOND_BONDING) waitForBond()
                        else if (!waitingForBond) readStatus()
                    } else {
                        disconnect(clearSaved = false, notify = false)
                        cb.onConnState(ConnState.DISCONNECTED, "未发现熹仔服务")
                    }
                }
            }

            @Suppress("DEPRECATION")
            override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) =
                handleRead(gen, c.uuid, status, c.value?.clone())

            override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) =
                handleRead(gen, c.uuid, status, value)

            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                main.post {
                    if (gen != connGen) return@post
                    main.removeCallbacks(opTimeoutTask)
                    busy = false
                    val sent = writingMirror
                    if (sent != null) {
                        writingMirror = null
                        mirroring = status == BluetoothGatt.GATT_SUCCESS
                        if (mirroring) {
                            val pose = sent[9].toInt()
                            actionUntil = if (pose == GardenArt.Pose.IDLE.ordinal || pose == GardenArt.Pose.SLEEP.ordinal)
                                0L else SystemClock.elapsedRealtime() + GardenMotion.ACTION_FRAMES * GardenMotion.FRAME_MS
                        } else if (status == 0x82) {
                            // C3 用 0x82 拒绝帧格式，0x81 表示暂忙。仅在本次连接降级一次。
                            pendingClock = null
                            if (!legacyMirror) {
                                legacyMirror = true
                                if (pendingMirror == null) pendingMirror = sent
                            } else {
                                rejectedMirror = true
                                pendingMirror = null
                            }
                        }
                    } else if (c.uuid == toolChar?.uuid) {
                        if (status != BluetoothGatt.GATT_SUCCESS) cb.onToolError()
                    } else if (status != BluetoothGatt.GATT_SUCCESS) {
                        pendingCmd = null
                        cb.onCommandError("指令被拒绝或版本过期 (code=$status)，正在刷新")
                    }
                    readStatus()
                }
            }
        }, BluetoothDevice.TRANSPORT_LE)
        if (gatt == null) fail("蓝牙连接未启动，请重试")
    }

    private fun handleRead(gen: Int, uuid: UUID, status: Int, value: ByteArray?) {
        main.post {
            if (gen != connGen) return@post
            if (uuid != statusChar?.uuid && uuid != gardenChar?.uuid) return@post
            main.removeCallbacks(opTimeoutTask)
            busy = false
            if (uuid == gardenChar?.uuid) {
                val rev = revision ?: return@post
                val data = if (status == BluetoothGatt.GATT_SUCCESS && value != null)
                    Protocol.parseGarden(value, rev) else null
                cb.onGarden(true, data)
                dispatchPending(rev)
                return@post
            }
            val state = if (status == BluetoothGatt.GATT_SUCCESS && value != null) Protocol.parseStatus(value) else null
            if (!ready && (status == BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION ||
                    status == BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION) &&
                    (waitingForBond || gatt?.device?.bondState == BluetoothDevice.BOND_BONDING)) {
                waitForBond()
                return@post
            }
            if (state == null) return@post fail("无法读取熹仔状态，请确认配对后重连 ($status)")
            if (!ready) {
                main.removeCallbacks(bondTimeoutTask)
                waitingForBond = false
                unregisterBond()
                pairingAddr = null
                val dev = gatt?.device ?: return@post
                val name = dev.name ?: "熹仔"
                prefs.edit().putString("last_addr", dev.address).putString("last_name", name).apply()
                ready = true
                cb.onConnState(ConnState.CONNECTED, "已连接 $name")
                schedulePoll()
            }
            val changed = revision != state.rev
            revision = state.rev
            if (state.phase != 0) {
                pendingMirror = null
                pendingClock = null
            }
            cb.onState(state)
            val garden = gardenChar
            if (garden == null || changed) cb.onGarden(garden != null, null)
            // 操作优先。即便版本不变，也要轮询邀请与消退。
            dispatchPending(state.rev)
            if (!busy && garden != null) {
                busy = gatt?.readCharacteristic(garden) == true
                if (busy) main.postDelayed(opTimeoutTask, 5_000L) else cb.onGarden(true, null)
            }
        }
    }

    private fun dispatchPending(rev: Long) {
        val next = pendingCmd
        pendingCmd = null
        val tool = pendingTool
        pendingTool = null
        if (next != null) {
            if (Protocol.matchesRevision(next, rev)) writeCmd(next)
            else cb.onCommandError("设备状态已更新，请重新操作")
        } else if (tool != null && SystemClock.elapsedRealtime() <= toolDeadline &&
            Protocol.matchesRevision(tool, rev)) writeCmd(tool, toolChar)
        else if (!busy && !rejectedMirror && supportsTools) {
            // 计时命令和工具优先。纯校时等方屏播完动作再由状态轮询发出。
            val frame = pendingMirror
            if (frame == null && SystemClock.elapsedRealtime() < actionUntil) return
            val bytes = frame ?: pendingClock?.frame() ?: return
            pendingMirror = null
            pendingClock = null
            if (legacyMirror) bytes.fill(0, 11)
            else if (frame != null) Mirror.setTime(bytes, Daylight.localSecond())
            writingMirror = bytes
            writeCmd(bytes,toolChar)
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
    private fun writeCmd(bytes: ByteArray, target: BluetoothGattCharacteristic? = cmdChar) {
        val g = gatt ?: return
        val c = target ?: return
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
            if (writingMirror != null) {
                writingMirror = null
                mirroring = false
            } else if (c === toolChar) cb.onToolError() else cb.onCommandError("发送失败，请稍后重试")
        }
    }

    private fun schedulePoll() {
        main.removeCallbacks(pollTask)
        main.postDelayed(pollTask, 1_000L)
    }

    private fun newScanCallback() = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) = accept(result)

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { accept(it) }
        }

        private fun accept(result: ScanResult) {
            if (activeScan !== this) return
            sawAny = true
            val dev = result.device
            val record = result.scanRecord
            val service = record?.serviceUuids?.contains(serviceId) == true
            try {
                val known = found[dev.address]
                val name = Discovery.label(service, record?.deviceName, known?.name ?: dev.name) ?: return
                found[dev.address] = ScannedDevice(name, dev.address, result.rssi,
                    dev.bondState == BluetoothDevice.BOND_BONDED)
                cb.onScanResult(found.values.toList())
                if (known?.rssi == null) cb.onScanState(true, "已发现熹仔，点下方设备名连接")
            } catch (_: SecurityException) {
                stopScan("请在系统设置中允许熹仔访问附近的设备")
            }
        }

        override fun onScanFailed(errorCode: Int) {
            if (activeScan !== this) return
            stopScan(if (errorCode == 6) "扫描太频繁，请等 30 秒后重试"
                else "系统扫描失败（错误 $errorCode），请重新打开手机蓝牙")
        }
    }
}
