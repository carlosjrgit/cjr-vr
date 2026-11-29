package com.example.vr180.player

import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/**
 * 視訊解碼器選擇器。
 * 預設優先使用硬體解碼器（與相容的非純軟體 vendor 解碼器作備援）；
 * 僅在最後一個版本硬解失敗且經評估可行時，才由播放器顯式啟用軟體解碼備援。
 * 音訊解碼器永遠放行，不套用視訊過濾規則。
 */
object HardwareOnly {
    val codecSelector: MediaCodecSelector = AdaptiveVideoCodecSelector()
}

class AdaptiveVideoCodecSelector(
    private val delegate: MediaCodecSelector = MediaCodecSelector.DEFAULT,
) : MediaCodecSelector {
    @Volatile
    var allowSoftwareFallback: Boolean = false

    override fun getDecoderInfos(
        mimeType: String,
        requiresSecureDecoder: Boolean,
        requiresTunnelingDecoder: Boolean,
    ): MutableList<MediaCodecInfo> {
        val all = delegate.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
        if (!MimeTypes.isVideo(mimeType)) return all.toMutableList()
        return selectVideoDecoderCandidates(
            all = all,
            isHardware = { it.hardwareAccelerated },
            isSoftwareOnly = { it.softwareOnly },
            allowSoftwareFallback = allowSoftwareFallback,
        ).toMutableList()
    }
}

/**
 * 純函式篩選與排序，方便 JVM 單元測試：
 * - 正常模式（allowSoftwareFallback = false）：硬體解碼器優先，其次為非純軟體的相容解碼器，排除純軟體解碼器。
 * - 軟體備援模式（allowSoftwareFallback = true）：優先選擇尚未失敗的非硬體解碼器，若無則退回全部清單。
 */
internal fun <T> selectVideoDecoderCandidates(
    all: List<T>,
    isHardware: (T) -> Boolean,
    isSoftwareOnly: (T) -> Boolean,
    allowSoftwareFallback: Boolean,
): List<T> {
    if (all.isEmpty()) return emptyList()
    if (!allowSoftwareFallback) {
        val hardware = all.filter(isHardware)
        val hybrid = all.filter { !isHardware(it) && !isSoftwareOnly(it) }
        return hardware + hybrid
    }
    val nonHardware = all.filter { !isHardware(it) }
    if (nonHardware.isEmpty()) return all
    val hybrid = nonHardware.filter { !isSoftwareOnly(it) }
    val software = nonHardware.filter(isSoftwareOnly)
    return hybrid + software
}
