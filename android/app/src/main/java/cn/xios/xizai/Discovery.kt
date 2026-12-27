package cn.xios.xizai

// 广播包和扫描响应可能分别到达。设备名仅用于发现，连接后仍须校验服务和配对。
internal object Discovery {
    private val namePattern = Regex("XIZAI-[0-9]{4}")
    fun matchesName(name: String?) = name != null && namePattern.matches(name)
    fun pairedName(name: String?) = matchesName(name) || name == "熹仔"

    fun label(hasService: Boolean, advertised: String?, cached: String?): String? = when {
        matchesName(advertised) -> advertised
        matchesName(cached) -> cached
        hasService -> "XIZAI"
        else -> null
    }

    fun summary(sawAny: Boolean, live: Int, pairedOnly: Int): String = when {
        live > 0 -> "发现 $live 台熹仔，点下方设备名连接"
        pairedOnly > 0 -> "未收到熹仔广播，可点下方「系统已配对」尝试直连"
        sawAny -> "收到了蓝牙广播，没找到熹仔。请确认已通电，且未连其他设备"
        else -> "手机未收到蓝牙广播。请检查蓝牙权限，保持亮屏，稍后重试"
    }
}
