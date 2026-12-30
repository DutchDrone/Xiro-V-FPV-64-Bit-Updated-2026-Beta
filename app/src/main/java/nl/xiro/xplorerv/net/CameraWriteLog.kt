package nl.xiro.xplorerv.net

data class CameraWriteRecord(
    val cmd: Int,
    val requested: String,
    val resultNote: String,
    val atMs: Long = System.currentTimeMillis(),
)

object CameraWriteLog {
    private val records = linkedMapOf<Int, CameraWriteRecord>()

    @Synchronized
    fun record(cmd: Int, requested: String, resultNote: String) {
        records[cmd] = CameraWriteRecord(cmd, requested, resultNote)
    }

    @Synchronized
    fun snapshot(): List<CameraWriteRecord> = records.values.toList()

    @Synchronized
    fun resetForTests() {
        records.clear()
    }

    fun render(dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        val wanted = listOf(2002, 2010, 2013, 2014, 2031, 3080, 2017)
        val lines = wanted.map { cmd ->
            val rec = snapshot().firstOrNull { it.cmd == cmd }
            if (rec == null) {
                "cmd=$cmd: —"
            } else {
                "cmd=$cmd requested=${rec.requested} · ${rec.resultNote} · atMs=${rec.atMs}"
            }
        }
        val header = if (dutch) "Laatste camera-writes (2002/2010/2013/2014 + extras):" else "Last camera writes (2002/2010/2013/2014 + extras):"
        return (listOf(header) + lines).joinToString("\n")
    }
}
