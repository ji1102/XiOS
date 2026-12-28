package cn.xios.xizai.companion

import java.io.*
import java.time.*
import java.util.Base64

/** App 私有存档。按精灵隔离，单次写入整份状态，拒绝损坏或未知版本，不做对象反序列化。 */
class PocketStore(
    private val read: (String) -> String?,
    private val write: (String, String) -> Unit
) : Store {
    private fun DataOutputStream.time(value: Instant?) = writeUTF(value?.toString().orEmpty())
    private fun DataInputStream.time() = readUTF().takeIf { it.isNotEmpty() }?.let { Instant.parse(it) }
    private fun DataInputStream.sizeChecked() = readInt().also { require(it in 0..available()) }

    override fun save(id: String, state: Save) {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            with(out) {
                writeUTF("XIZAI/1")
                writeUTF(state.id)
                writeUTF(state.spirit.name)
                time(state.tick)
                writeLong(state.seed)
                val history = state.growth.history()
                writeInt(history.size)
                history.forEach { (day, counts) ->
                    writeLong(day.toEpochDay())
                    counts.forEach { writeByte(it) }
                }
                writeUTF(state.growth.adult?.name.orEmpty())
                writeInt(state.growth.seen.size)
                state.growth.seen.forEach { writeUTF(it) }
                with(state.feeling) {
                    writeByte(energy); writeByte(mood); writeByte(curiosity); writeByte(safety); writeByte(social)
                }
                writeUTF(state.last?.name.orEmpty())
                time(state.busyUntil)
                writeInt(state.memories.size)
                for (m in state.memories.values) {
                    writeUTF(m.key); writeUTF(m.kind.name); writeUTF(m.text); time(m.at)
                    writeUTF(m.source.name); writeBoolean(m.confirmed); time(m.expires); time(m.due)
                    writeBoolean(m.reminded); writeBoolean(m.resolved)
                }
                with(state.policy) {
                    writeInt(limit); writeUTF(cooldown.toString()); writeUTF(start.toString()); writeUTF(end.toString())
                }
                time(state.lastSent)
                writeInt(state.sent.size)
                state.sent.forEach { (day, n) -> writeLong(day.toEpochDay()); writeInt(n) }
                time(state.pending?.created)
                writeUTF(state.pending?.key.orEmpty())
                writeUTF(state.previousKey.orEmpty())
            }
        }
        write(id, Base64.getEncoder().encodeToString(bytes.toByteArray()))
    }

    override fun load(id: String): Save? {
        val encoded = read(id) ?: return null
        return DataInputStream(ByteArrayInputStream(Base64.getDecoder().decode(encoded))).use { input ->
            with(input) {
                require(readUTF() == "XIZAI/1" && readUTF() == id)
                val s = Save(id, Spirit.valueOf(readUTF()), requireNotNull(time()), readLong())
                repeat(sizeChecked()) {
                    val day = LocalDate.ofEpochDay(readLong())
                    s.growth.restoreDay(day, List(3) { readUnsignedByte() })
                }
                s.growth.restoreAdult(readUTF().takeIf { it.isNotEmpty() }?.let { Route.valueOf(it) })
                repeat(sizeChecked()) { s.growth.seen.add(readUTF()) }
                fun value() = readUnsignedByte().also { require(it <= 100) }
                s.feeling = Feeling(value(), value(), value(), value(), value())
                s.last = readUTF().takeIf { it.isNotEmpty() }?.let { Action.valueOf(it) }
                s.busyUntil = requireNotNull(time())
                repeat(sizeChecked()) {
                    val key = readUTF()
                    s.memories[key] = Memory(key, Kind.valueOf(readUTF()), readUTF(), requireNotNull(time()),
                        Source.valueOf(readUTF()), readBoolean(), time(), time(), readBoolean(), readBoolean())
                }
                s.policy = Policy(readInt(), Duration.parse(readUTF()), LocalTime.parse(readUTF()), LocalTime.parse(readUTF()))
                s.lastSent = time()
                repeat(sizeChecked()) { s.sent[LocalDate.ofEpochDay(readLong())] = readInt() }
                val created = time()
                val key = readUTF().ifEmpty { null }
                if (created != null) s.pending = Pending(key, created)
                s.previousKey = readUTF().ifEmpty { null }
                require(available() == 0)
                s
            }
        }
    }
}
