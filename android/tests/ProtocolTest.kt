package cn.xios.xizai

fun main(args: Array<String>) {
    val proc = ProcessBuilder(args.single()).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    val input = proc.inputStream.bufferedReader()
    val out = proc.outputStream.bufferedWriter()
    fun receive(expected: Int): Protocol.XizaiState {
        val (code, hex) = input.readLine().split(' ')
        check(code.toInt() == expected)
        val data = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return checkNotNull(Protocol.parseStatus(data))
    }
    try {
        var s = receive(200)
        fun send(ms: Int, cmd: ByteArray, expected: Int = 200) {
            out.write("$ms ${cmd.size} " + cmd.joinToString("") { "%02x".format(it) } + "\n")
            out.flush()
            s = receive(expected)
        }
        check(s.rev == 0xfedcba98L && s.remainingSec == 1500 && s.rounds == 3L)
        val start = Protocol.buildSimpleCmd(1, s.rev)
        check(Protocol.matchesRevision(start, s.rev))
        send(0, start)
        check(s.phase == 1 && !Protocol.matchesRevision(start, s.rev))
        send(0, start, 409)
        send(10000, Protocol.buildSimpleCmd(2, s.rev))
        check(s.paused && s.remainingSec == 1490)
        send(41000, Protocol.buildSimpleCmd(3, s.rev))
        check(!s.paused && s.remainingSec == 1490)
        send(42000, Protocol.buildSimpleCmd(4, s.rev))
        check(s.phase == 0 && s.rounds == 3L)
        for (id in 1..5) send(43000, Protocol.buildActionCmd(id, s.rev))
        send(44000, Protocol.buildSettingsCmd(1, 2, 100, 5, s.rev))
        check(s.focusMin == 1 && s.restMin == 2 && s.brightness == 100 && s.screenOffMin == 5)
        send(44000, Protocol.buildSettingsCmd(0, 2, 100, 5, s.rev), 400)
        for (op in 7..9) send(45000, Protocol.buildSimpleCmd(op, s.rev))
        check(Protocol.validateSettings(0, 2, 100, 5) != null)
        check(Protocol.parseStatus(ByteArray(19)) == null && Protocol.parseStatus(ByteArray(20)) == null)
        check(listOf(0L, 1L, 4L, 12L, 30L).map { Protocol.levelOf(it).level } == (1..5).toList())
        println("Kotlin <-> C BLE v1 OK")
    } finally {
        out.close()
        input.close()
        proc.destroy()
    }
}
