package com.example.vr180.subtitle

/**
 * Parser SRT simples (sem dependências externas).
 * Suporta CRLF/LF/CR, BOM UTF-8, timestamps com vírgula ou ponto e múltiplas linhas por cue.
 * Remove tags simples (<i>, <b>, <u>, {\anN}) e ignora cues inválidas sem lançar exceção.
 */
object SrtParser {

    private const val MAX_INPUT_CHARS = 4 * 1024 * 1024
    private const val MAX_CUES = 20_000

    private val TIME_LINE = Regex(
        """^\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})(?:\s.*)?$"""
    )
    private val STRIP_TAGS = Regex("""</?[ibuIBU]>|\{\\an\d+\}""")

    fun parse(text: String): List<SubtitleCue> = runCatching {
        if (text.isBlank() || text.length > MAX_INPUT_CHARS) return emptyList()
        val normalized = text
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')

        val cues = ArrayList<SubtitleCue>()
        val blocks = normalized.split(Regex("""\n[ \t]*\n+"""))
        for (block in blocks) {
            if (cues.size >= MAX_CUES) break
            val lines = block.split('\n').map { it.trimEnd() }.dropWhile { it.isBlank() }
            if (lines.isEmpty()) continue

            val timeIdx = lines.indexOfFirst { TIME_LINE.matches(it) }
            if (timeIdx < 0) continue

            val match = TIME_LINE.matchEntire(lines[timeIdx]) ?: continue
            val startMs = toMs(
                match.groupValues[1],
                match.groupValues[2],
                match.groupValues[3],
                match.groupValues[4],
            )
            val endMs = toMs(
                match.groupValues[5],
                match.groupValues[6],
                match.groupValues[7],
                match.groupValues[8],
            )
            if (startMs < 0L || endMs <= startMs) continue

            val cleaned = lines.drop(timeIdx + 1)
                .map { STRIP_TAGS.replace(it, "").trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
            if (cleaned.isNotEmpty()) {
                cues += SubtitleCue(startMs = startMs, endMs = endMs, text = cleaned)
            }
        }
        cues
    }.getOrDefault(emptyList())

    private fun toMs(h: String, m: String, s: String, ms: String): Long {
        val hours = h.toLongOrNull() ?: return -1L
        val mins = m.toLongOrNull() ?: return -1L
        val secs = s.toLongOrNull() ?: return -1L
        val millis = ms.padEnd(3, '0').toLongOrNull() ?: return -1L
        if (mins >= 60L || secs >= 60L) return -1L
        return ((hours * 60L + mins) * 60L + secs) * 1000L + millis
    }
}
