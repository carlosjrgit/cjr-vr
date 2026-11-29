package com.example.vr180.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Point
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import android.util.LruCache
import com.example.vr180.smb.SmbRepository
import com.hierynomus.smbj.share.File as SmbFile
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * 背景擷取並快取影片縮圖（支援本機 SAF 與 NAS SMB），供 VR 影片庫格狀縮圖顯示。
 * 使用獨立單執行緒與上限 24 張的 LruCache，不阻塞主執行緒、GL 執行緒或設定檔讀寫。
 */
class ThumbnailLoader(
    context: Context,
    private val onLoaded: () -> Unit,
) {
    private val appContext = context.applicationContext
    private val cache = LruCache<String, Bitmap>(MAX_CACHED)
    private val attempted = ConcurrentHashMap<String, Boolean>()
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var released = false

    /**
     * 取得縮圖；若尚未載入則回傳 null 並在背景排程擷取（優先用解析度最低的版本加速擷取）。
     */
    fun get(uris: List<String>): Bitmap? {
        val uriStr = uris.lastOrNull()?.takeIf { it.isNotBlank() } ?: return null
        synchronized(cache) { cache.get(uriStr) }?.let { return it }
        if (!released && attempted.putIfAbsent(uriStr, true) == null) {
            executor.execute {
                if (released) return@execute
                val bmp = runCatching { extractThumbnail(uriStr) }.getOrNull()
                if (bmp != null && !released) {
                    synchronized(cache) { cache.put(uriStr, bmp) }
                    onLoaded()
                }
            }
        }
        return null
    }

    fun release() {
        released = true
        executor.shutdownNow()
        synchronized(cache) { cache.evictAll() }
        attempted.clear()
    }

    private fun extractThumbnail(uriStr: String): Bitmap? {
        val uri = Uri.parse(uriStr)
        return when (uri.scheme) {
            "content" -> extractLocalThumbnail(uri)
            "smb" -> extractSmbThumbnail(uri)
            else -> null
        }
    }

    private fun extractLocalThumbnail(uri: Uri): Bitmap? {
        // 先嘗試系統 DocumentsProvider 快取縮圖（最快）
        val providerThumb = runCatching {
            DocumentsContract.getDocumentThumbnail(
                appContext.contentResolver,
                uri,
                Point(THUMB_W, THUMB_H),
                null,
            )
        }.getOrNull()
        if (providerThumb != null) return scaleDownIfNeeded(providerThumb)

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, uri)
            grabFrame(retriever)
        } catch (e: Exception) {
            Log.d(TAG, "Local thumbnail failed for $uri: ${e.message}")
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractSmbThumbnail(uri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(SmbMediaDataSource(uri))
            grabFrame(retriever)
        } catch (e: Exception) {
            Log.d(TAG, "SMB thumbnail failed for $uri: ${e.message}")
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun grabFrame(retriever: MediaMetadataRetriever): Bitmap? {
        val frame = retriever.getScaledFrameAtTime(
            PREVIEW_TIME_US,
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            THUMB_W,
            THUMB_H,
        ) ?: retriever.getScaledFrameAtTime(
            0L,
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            THUMB_W,
            THUMB_H,
        )
        return frame?.let(::scaleDownIfNeeded)
    }

    private fun scaleDownIfNeeded(bmp: Bitmap): Bitmap {
        if (bmp.width <= THUMB_W && bmp.height <= THUMB_H) return bmp
        val scale = minOf(THUMB_W.toFloat() / bmp.width, THUMB_H.toFloat() / bmp.height)
        val w = (bmp.width * scale).toInt().coerceAtLeast(1)
        val h = (bmp.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bmp, w, h, true)
        if (scaled !== bmp) bmp.recycle()
        return scaled
    }

    /** 給 MediaMetadataRetriever 讀取 NAS SMB 檔案的隨機存取資料源。 */
    private class SmbMediaDataSource(private val uri: Uri) : MediaDataSource() {
        private var file: SmbFile? = null
        private var fileSize = -1L
        private val chunk = ByteArray(SMB_CHUNK_BYTES)
        private var chunkStart = -1L
        private var chunkLen = 0

        @Synchronized
        private fun ensureOpen(): SmbFile {
            file?.let { return it }
            val f = SmbRepository.openRead(uri)
            file = f
            fileSize = f.fileInformation.standardInformation.endOfFile
            return f
        }

        @Synchronized
        override fun getSize(): Long {
            if (fileSize < 0L) ensureOpen()
            return fileSize
        }

        @Synchronized
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (size <= 0) return 0
            val f = ensureOpen()
            if (position >= fileSize) return -1
            if (position < chunkStart || position >= chunkStart + chunkLen) {
                chunkStart = position
                var filled = 0
                val want = minOf(SMB_CHUNK_BYTES.toLong(), fileSize - position).toInt()
                while (filled < want) {
                    val r = f.read(chunk, position + filled, filled, want - filled)
                    if (r <= 0) break
                    filled += r
                }
                chunkLen = filled
            }
            if (chunkLen <= 0) return -1
            val idx = (position - chunkStart).toInt()
            val n = minOf(size, chunkLen - idx)
            System.arraycopy(chunk, idx, buffer, offset, n)
            return n
        }

        @Synchronized
        override fun close() {
            try {
                file?.close()
            } catch (_: IOException) {
            } catch (_: Exception) {
            } finally {
                file = null
                chunkLen = 0
            }
        }
    }

    private companion object {
        const val TAG = "VR180Thumbs"
        const val MAX_CACHED = 24
        const val THUMB_W = 320
        const val THUMB_H = 180
        const val PREVIEW_TIME_US = 1_500_000L
        const val SMB_CHUNK_BYTES = 256 * 1024
    }
}
