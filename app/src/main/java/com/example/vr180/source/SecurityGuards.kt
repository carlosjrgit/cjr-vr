package com.example.vr180.source

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Validadores e limites defensivos contra path traversal, leitura ilimitada em memória (OOM)
 * e log forging em entradas vindas de compartilhamentos SMB ou arquivos locais externos.
 */
object SecurityGuards {
    const val MAX_SIDECAR_JSON_BYTES = 256 * 1024       // 256 KB
    const val MAX_SUBTITLE_BYTES = 4 * 1024 * 1024      // 4 MB
    private const val MAX_PATH_CHARS = 4096
    private const val MAX_FILENAME_CHARS = 255

    /**
     * Valida e normaliza um caminho relativo dentro de um compartilhamento SMB.
     * Rejeita traversal (`..`, `.`), caracteres de controle, NUL e prefixos de drive (`C:`).
     */
    fun sanitizeSmbRelativePath(raw: String): String {
        require(raw.length <= MAX_PATH_CHARS) { "SMB path exceeds maximum length" }
        require(raw.none { it.code < 0x20 || it.code == 0x7F }) { "SMB path contains control characters" }
        val trimmed = raw.trim('/', '\\')
        if (trimmed.isEmpty()) return ""
        val segments = trimmed.split('/', '\\').filter { it.isNotEmpty() }
        for (seg in segments) {
            require(seg != "." && seg != "..") { "SMB path traversal segment rejected" }
            require(!seg.contains(':')) { "SMB path contains invalid drive/stream separator" }
        }
        return segments.joinToString("\\")
    }

    /** Valida um nome de arquivo único (sem separadores de diretório, traversal ou controles). */
    fun validateLocalFileName(name: String): String {
        require(name.isNotBlank()) { "Filename must not be blank" }
        require(name.length <= MAX_FILENAME_CHARS) { "Filename exceeds maximum length" }
        require(name.none { it.code < 0x20 || it.code == 0x7F }) { "Filename contains control characters" }
        require(!name.contains('/') && !name.contains('\\')) { "Filename must not contain path separators" }
        require(name != "." && name != "..") { "Filename traversal rejected" }
        return name
    }

    /**
     * Lê no máximo [maxBytes] de [input]. Retorna null se o arquivo ultrapassar o limite,
     * prevenindo OOM causado por arquivos malformados ou excessivamente grandes.
     */
    fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray? {
        require(maxBytes > 0) { "maxBytes must be positive" }
        val out = ByteArrayOutputStream(minOf(maxBytes, 8192))
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** Remove quebras de linha e caracteres de controle para evitar log forging. */
    fun sanitizeLogValue(value: String?): String =
        value.orEmpty().map { if (it.code < 0x20 || it.code == 0x7F) ' ' else it }.joinToString("")
}
