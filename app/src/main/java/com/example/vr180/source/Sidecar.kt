package com.example.vr180.source

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.example.vr180.smb.SmbRepository
import org.json.JSONObject
import java.io.IOException
import java.text.Normalizer

/** 場景校正檔（影片旁的 xxx.vr180.json）的位置。 */
sealed class SidecarRef {
    data class Smb(val uri: String) : SidecarRef()
    data class Local(val tree: String, val parentId: String, val name: String) : SidecarRef()

    /** 手機本機備份用的鍵值。 */
    val key: String
        get() = when (this) {
            is Smb -> uri
            is Local -> "local:$tree|$parentId|$name"
        }

    fun encode(): String = when (this) {
        is Smb -> JSONObject().put("kind", "smb").put("uri", uri)
        is Local -> JSONObject().put("kind", "local").put("tree", tree)
            .put("parentId", parentId).put("name", name)
    }.toString()

    /**
     * 解析同目錄、同主檔名但不同副檔名的相鄰檔案（例如由 `.vr180.json` 換成 `.srt`）。
     * SidecarRef 由影片檔名推導而來（不依賴 JSON 是否存在）；若不含 `.vr180.json` 後綴則維持原樣。
     */
    fun resolveSibling(ext: String): SidecarRef = when (this) {
        is Smb -> {
            val base = uri.removeSuffix(".vr180.json")
            if (base == uri) this else Smb(base + ext)
        }
        is Local -> {
            val base = name.removeSuffix(".vr180.json")
            if (base == name) this else Local(tree, parentId, base + ext)
        }
    }

    companion object {
        fun decode(s: String?): SidecarRef? = s?.let {
            runCatching {
                val o = JSONObject(it)
                when (o.getString("kind")) {
                    "smb" -> Smb(o.getString("uri"))
                    "local" -> Local(o.getString("tree"), o.getString("parentId"), o.getString("name"))
                    else -> null
                }
            }.getOrNull()
        }
    }
}

/** 讀寫場景校正檔。會做 I/O，請在背景執行緒呼叫。 */
class SidecarIo(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    fun read(ref: SidecarRef): String? = when (ref) {
        is SidecarRef.Smb -> SmbRepository.readText(Uri.parse(ref.uri), SecurityGuards.MAX_SIDECAR_JSON_BYTES)
        is SidecarRef.Local -> findChild(ref)?.let { uri ->
            resolver.openInputStream(uri)?.use {
                SecurityGuards.readBoundedBytes(it, SecurityGuards.MAX_SIDECAR_JSON_BYTES)
            }?.toString(Charsets.UTF_8)
        }
    }

    /** 讀取原始位元組（供字幕等需要自行判斷編碼的檔案使用；SMB 目前透過 readText 以 UTF-8 讀取）。 */
    fun readBytes(ref: SidecarRef): ByteArray? = when (ref) {
        is SidecarRef.Smb -> runCatching {
            SmbRepository.readText(Uri.parse(ref.uri), SecurityGuards.MAX_SUBTITLE_BYTES)?.toByteArray(Charsets.UTF_8)
        }.getOrNull()
        is SidecarRef.Local -> findChild(ref)?.let { uri ->
            resolver.openInputStream(uri)?.use {
                SecurityGuards.readBoundedBytes(it, SecurityGuards.MAX_SUBTITLE_BYTES)
            }
        }
    }

    /**
     * 依目前播放影片的實際檔名（優先）與分組後的基準檔名（備援），
     * 在同資料夾尋找同主檔名的 .srt（忽略大小寫與 Unicode 正規化差異）。
     * 回傳 (找到的字幕檔名, 原始位元組)，找不到時回傳 null。
     */
    fun readMatchingSubtitleBytes(videoUri: String?, sidecar: SidecarRef?): Pair<String, ByteArray>? {
        val videoName = resolveVideoDisplayName(videoUri)
        val exactStem = videoName?.let(::stripExtension)?.takeIf { it.isNotBlank() }
        val sidecarStem = when (sidecar) {
            is SidecarRef.Smb -> Uri.parse(sidecar.uri).lastPathSegment?.removeSuffix(".vr180.json")
            is SidecarRef.Local -> sidecar.name.removeSuffix(".vr180.json")
            null -> null
        }?.takeIf { it.isNotBlank() }

        val targetStems = listOfNotNull(exactStem, sidecarStem).distinct()
        if (targetStems.isEmpty()) return null

        return when (sidecar) {
            is SidecarRef.Local -> readLocalSubtitle(sidecar, targetStems)
            is SidecarRef.Smb -> readSmbSubtitle(videoUri ?: sidecar.uri, targetStems)
            null -> if (videoUri?.startsWith("smb:") == true) readSmbSubtitle(videoUri, targetStems) else null
        }
    }

    private fun resolveVideoDisplayName(videoUri: String?): String? {
        if (videoUri.isNullOrBlank()) return null
        val uri = Uri.parse(videoUri)
        if (uri.scheme == "content") {
            val queried = runCatching {
                resolver.query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()
            if (!queried.isNullOrBlank()) return queried
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun readLocalSubtitle(ref: SidecarRef.Local, targetStems: List<String>): Pair<String, ByteArray>? {
        val tree = Uri.parse(ref.tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, ref.parentId)
        val matches = HashMap<Int, Pair<String, String>>() // stem priority -> (docId, displayName)
        resolver.query(
            children, arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME), null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val docId = c.getString(0) ?: continue
                val displayName = c.getString(1) ?: continue
                val rank = matchSubtitleStemIndex(displayName, targetStems)
                if (rank >= 0 && rank !in matches) {
                    matches[rank] = docId to displayName
                }
            }
        }
        val best = matches.entries.minByOrNull { it.key }?.value ?: return null
        val docUri = DocumentsContract.buildDocumentUriUsingTree(tree, best.first)
        val bytes = resolver.openInputStream(docUri)?.use {
            SecurityGuards.readBoundedBytes(it, SecurityGuards.MAX_SUBTITLE_BYTES)
        } ?: return null
        return best.second to bytes
    }

    private fun readSmbSubtitle(smbUriStr: String, targetStems: List<String>): Pair<String, ByteArray>? {
        val uri = Uri.parse(smbUriStr)
        val host = uri.host ?: return null
        val segs = uri.pathSegments
        if (segs.size < 2) return null
        val shareName = segs[0]
        val dir = segs.drop(1).dropLast(1).joinToString("/")
        fun joinDir(name: String) = if (dir.isEmpty()) name else "$dir/$name"

        // 先直接嘗試精確檔名（少一次目錄列表網路往返）
        for (stem in targetStems) {
            val fileName = "$stem.srt"
            val candidateUri = SmbRepository.buildUri(host, shareName, joinDir(fileName))
            val text = runCatching { SmbRepository.readText(candidateUri) }.getOrNull()
            if (text != null) return fileName to text.toByteArray(Charsets.UTF_8)
        }
        // 備援：列同資料夾比對（處理 .SRT 大寫、檔名大小寫不同或 Unicode NFC/NFD 差異）
        val entries = runCatching { SmbRepository.list(host, shareName, dir) }.getOrNull() ?: return null
        val best = entries.asSequence()
            .filter { !it.isDir }
            .mapNotNull { entry ->
                val rank = matchSubtitleStemIndex(entry.name, targetStems)
                if (rank >= 0) rank to entry.name else null
            }
            .minByOrNull { it.first }
            ?.second ?: return null
        val matchedUri = SmbRepository.buildUri(host, shareName, joinDir(best))
        val text = runCatching { SmbRepository.readText(matchedUri) }.getOrNull() ?: return null
        return best to text.toByteArray(Charsets.UTF_8)
    }

    /** 唯讀位置（NAS 唯讀共用、無寫入權限的資料夾）會丟出例外。 */
    fun write(ref: SidecarRef, text: String) {
        when (ref) {
            is SidecarRef.Smb -> SmbRepository.writeText(Uri.parse(ref.uri), text)
            is SidecarRef.Local -> {
                val safeName = SecurityGuards.validateLocalFileName(ref.name)
                val tree = Uri.parse(ref.tree)
                val target = findChild(ref) ?: DocumentsContract.createDocument(
                    resolver,
                    DocumentsContract.buildDocumentUriUsingTree(tree, ref.parentId),
                    "application/json",
                    safeName,
                ) ?: throw IOException("Cannot create $safeName")
                resolver.openOutputStream(target, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                    ?: throw IOException("Cannot write $safeName")
            }
        }
    }

    private fun findChild(ref: SidecarRef.Local): Uri? {
        val tree = Uri.parse(ref.tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, ref.parentId)
        resolver.query(
            children, arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME), null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == ref.name) return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
            }
        }
        return null
    }
}

internal fun stripExtension(fileName: String): String {
    val dot = fileName.lastIndexOf('.')
    return if (dot > 0) fileName.substring(0, dot) else fileName
}

/** 回傳符合的 targetStem 索引（越小越優先），不符或非 .srt 則回傳 -1。 */
internal fun matchSubtitleStemIndex(candidateName: String, targetStems: List<String>): Int {
    if (!candidateName.endsWith(".srt", ignoreCase = true) || candidateName.length <= 4) return -1
    val candNorm = Normalizer.normalize(candidateName.dropLast(4), Normalizer.Form.NFC)
    return targetStems.indexOfFirst { stem ->
        Normalizer.normalize(stem, Normalizer.Form.NFC).equals(candNorm, ignoreCase = true)
    }
}
