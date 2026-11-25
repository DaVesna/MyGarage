package it.davide.mygarage.core.backup

/** CSV per Excel italiano: UTF-8 con BOM, separatore `;`, virgolette RFC 4180, righe CRLF. */
object Csv {
    const val SEPARATOR = ';'
    const val BOM = "\uFEFF"

    fun write(rows: List<List<String>>): String = buildString {
        append(BOM)
        rows.forEach { row ->
            row.forEachIndexed { i, value ->
                if (i > 0) append(SEPARATOR)
                append(escape(value))
            }
            append("\r\n")
        }
    }

    private fun escape(value: String): String {
        val needsQuotes = value.any { it == SEPARATOR || it == '"' || it == '\n' || it == '\r' } ||
            value.startsWith(' ') || value.endsWith(' ')
        return if (needsQuotes) "\"" + value.replace("\"", "\"\"") + "\"" else value
    }

    /** Riga letta, con il numero della riga del file in cui inizia (da 1). */
    data class Record(val line: Int, val fields: List<String>)

    /** Accetta CRLF e LF, campi con a capo tra virgolette, BOM facoltativo. Le righe vuote si saltano. */
    fun parse(text: String): List<Record> {
        val input = text.removePrefix(BOM)
        val records = mutableListOf<Record>()
        var fields = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var line = 1
        var startLine = 1
        var i = 0

        fun endField() {
            fields.add(field.toString())
            field.setLength(0)
        }

        fun endRecord() {
            endField()
            if (fields.any { it.isNotEmpty() }) records.add(Record(startLine, fields))
            fields = mutableListOf()
        }

        while (i < input.length) {
            val c = input[i]
            when {
                quoted && c == '"' && input.getOrNull(i + 1) == '"' -> {
                    field.append('"')
                    i++
                }
                quoted && c == '"' -> quoted = false
                quoted -> {
                    if (c == '\n') line++
                    field.append(c)
                }
                c == '"' && field.isEmpty() -> quoted = true
                c == SEPARATOR -> endField()
                c == '\r' && input.getOrNull(i + 1) == '\n' -> Unit
                c == '\n' || c == '\r' -> {
                    endRecord()
                    line++
                    startLine = line
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || fields.isNotEmpty()) endRecord()
        return records
    }
}
