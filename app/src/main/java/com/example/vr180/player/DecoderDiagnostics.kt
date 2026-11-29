package com.example.vr180.player

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo.CodecProfileLevel
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Tracks
import androidx.media3.common.util.CodecSpecificDataUtil
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import java.util.Locale
import kotlin.math.roundToInt

internal const val DECODER_LOG_TAG = "VR180Decoder"

// 軟體解碼可行性上限：避免在手機 CPU 上強行解碼 5.7K/8K 或 4K60 造成卡頓、過熱或 OOM
private const val SW_MAX_DIM_8BIT = 4096
private const val SW_MAX_PIXELS_8BIT = 4096L * 2160L
private const val SW_MAX_PPS_8BIT = 4096L * 2160L * 30L
private const val SW_MAX_DIM_HIGH_BIT = 2560
private const val SW_MAX_PIXELS_HIGH_BIT = 2560L * 1440L
private const val SW_MAX_PPS_HIGH_BIT = 130_000_000L

internal data class VideoFormatInfo(
    val mimeType: String?,
    val codecs: String?,
    val width: Int,
    val height: Int,
    val frameRate: Float,
    val profile: String?,
    val bitDepth: Int?,
    val hdr: Boolean,
) {
    val codecLabel: String get() = codecShortName(mimeType)

    fun resolutionText(): String? =
        if (width > 0 && height > 0) "${width}×${height}" else null

    fun fpsText(): String? {
        if (frameRate <= 0f) return null
        val rounded = frameRate.roundToInt()
        return if (kotlin.math.abs(frameRate - rounded) < 0.05f) {
            "${rounded}fps"
        } else {
            String.format(Locale.US, "%.2ffps", frameRate)
        }
    }

    /** 給 VR 狀態列用的精簡摘要（最多 2 行空間，必須簡潔）。 */
    fun shortSummary(): String {
        val parts = ArrayList<String>(5)
        parts += codecLabel
        profile?.takeIf { it.isNotBlank() }?.let { parts += it }
        bitDepth?.let { depth ->
            // 避免像 "Main 10 10-bit" 重複太多，仍清楚標示位元深度
            if (profile?.contains("$depth", ignoreCase = true) != true) parts += "${depth}-bit"
        }
        resolutionText()?.let { parts += it }
        fpsText()?.let { parts += it }
        return parts.joinToString(" ")
    }

    /** 給 Logcat 用的完整結構化摘要，包含 codec、解析度、FPS、profile 與 bit depth。 */
    fun logSummary(): String {
        val res = if (width > 0 && height > 0) "${width}x${height}" else "unknown"
        val fps = if (frameRate > 0f) String.format(Locale.US, "%.2f", frameRate) else "unknown"
        val depth = bitDepth?.let { "${it}bit" } ?: "unknown"
        return "codec=$codecLabel mime=${mimeType ?: "unknown"} codecs=${codecs ?: "none"} " +
            "res=$res fps=$fps profile=${profile ?: "unknown"} bitDepth=$depth hdr=$hdr"
    }
}

internal enum class DecoderFailureKind {
    CODEC_UNSUPPORTED,
    RESOLUTION_OR_RATE_EXCEEDED,
    DECODER_INIT_FAILED,
    DECODING_FAILED,
    AUDIO_DECODER_FAILED,
}

internal data class DecoderAttempt(
    val decoderName: String?,
    val diagnosticInfo: String?,
    val causeClass: String?,
    val causeMessage: String?,
)

internal data class DecoderErrorReport(
    val kind: DecoderFailureKind,
    val errorCode: Int,
    val errorCodeName: String,
    val isAudio: Boolean,
    val format: Format?,
    val formatInfo: VideoFormatInfo?,
    val audioMimeType: String?,
    val rendererName: String?,
    val rendererFormatSupport: Int?,
    val attempts: List<DecoderAttempt>,
    val hardwareDecodersAvailable: Int,
    val softwareDecodersAvailable: Int,
) {
    fun detailSummary(): String {
        if (isAudio) {
            val audio = audioMimeType?.removePrefix("audio/")?.uppercase(Locale.US) ?: errorCodeName
            val decoder = attempts.firstOrNull()?.decoderName
            return if (decoder != null) "$audio · $decoder" else audio
        }
        val fmt = formatInfo?.shortSummary()?.takeIf { it.isNotBlank() }
        val decoder = attempts.firstOrNull()?.decoderName
        return when (kind) {
            DecoderFailureKind.DECODER_INIT_FAILED,
            DecoderFailureKind.DECODING_FAILED ->
                listOfNotNull(decoder, fmt).joinToString(" · ").ifBlank { errorCodeName }
            else -> fmt ?: errorCodeName
        }
    }

    fun toLogString(): String {
        val tried = if (attempts.isEmpty()) {
            "none"
        } else {
            attempts.joinToString(" -> ") { a ->
                buildString {
                    append(a.decoderName ?: "no_decoder")
                    if (!a.diagnosticInfo.isNullOrBlank()) append("[${a.diagnosticInfo}]")
                    if (!a.causeClass.isNullOrBlank()) {
                        append("(${a.causeClass}")
                        if (!a.causeMessage.isNullOrBlank()) append(": ${a.causeMessage}")
                        append(")")
                    }
                }
            }
        }
        val fmtPart = if (isAudio) {
            "audioMime=${audioMimeType ?: "unknown"}"
        } else {
            formatInfo?.logSummary() ?: "videoFormat=unknown"
        }
        return "Decoder error: kind=$kind code=$errorCodeName($errorCode) " +
            "renderer=${rendererName ?: "unknown"} formatSupport=${formatSupportName(rendererFormatSupport)} " +
            "$fmtPart hwDecoders=$hardwareDecodersAvailable swDecoders=$softwareDecodersAvailable " +
            "attempts=[$tried]"
    }
}

internal data class SoftwareFallbackEvaluation(
    val viable: Boolean,
    val reason: String,
    val candidateNames: List<String> = emptyList(),
)

internal fun codecShortName(mimeType: String?): String = when (mimeType) {
    MimeTypes.VIDEO_H265 -> "HEVC"
    MimeTypes.VIDEO_H264 -> "H.264"
    MimeTypes.VIDEO_AV1 -> "AV1"
    MimeTypes.VIDEO_VP9 -> "VP9"
    MimeTypes.VIDEO_VP8 -> "VP8"
    MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"
    MimeTypes.VIDEO_MP4V -> "MPEG-4"
    MimeTypes.VIDEO_H263 -> "H.263"
    MimeTypes.VIDEO_MPEG2 -> "MPEG-2"
    null -> "unknown"
    else -> mimeType.removePrefix("video/").uppercase(Locale.US)
}

internal fun profileName(mimeType: String?, profile: Int?, codecs: String?): String? {
    if (profile != null) {
        val mapped = when (mimeType) {
            MimeTypes.VIDEO_H265 -> when (profile) {
                CodecProfileLevel.HEVCProfileMain -> "Main"
                CodecProfileLevel.HEVCProfileMain10 -> "Main 10"
                CodecProfileLevel.HEVCProfileMainStill -> "Main Still"
                CodecProfileLevel.HEVCProfileMain10HDR10 -> "Main 10 HDR10"
                CodecProfileLevel.HEVCProfileMain10HDR10Plus -> "Main 10 HDR10+"
                else -> "Profile $profile"
            }
            MimeTypes.VIDEO_H264 -> when (profile) {
                CodecProfileLevel.AVCProfileBaseline -> "Baseline"
                CodecProfileLevel.AVCProfileConstrainedBaseline -> "Constrained Baseline"
                CodecProfileLevel.AVCProfileMain -> "Main"
                CodecProfileLevel.AVCProfileExtended -> "Extended"
                CodecProfileLevel.AVCProfileHigh -> "High"
                CodecProfileLevel.AVCProfileConstrainedHigh -> "Constrained High"
                CodecProfileLevel.AVCProfileHigh10 -> "High 10"
                CodecProfileLevel.AVCProfileHigh422 -> "High 4:2:2"
                CodecProfileLevel.AVCProfileHigh444 -> "High 4:4:4"
                else -> "Profile $profile"
            }
            MimeTypes.VIDEO_VP9 -> when (profile) {
                CodecProfileLevel.VP9Profile0 -> "Profile 0"
                CodecProfileLevel.VP9Profile1 -> "Profile 1"
                CodecProfileLevel.VP9Profile2 -> "Profile 2"
                CodecProfileLevel.VP9Profile2HDR -> "Profile 2 HDR"
                CodecProfileLevel.VP9Profile2HDR10Plus -> "Profile 2 HDR10+"
                CodecProfileLevel.VP9Profile3 -> "Profile 3"
                CodecProfileLevel.VP9Profile3HDR -> "Profile 3 HDR"
                CodecProfileLevel.VP9Profile3HDR10Plus -> "Profile 3 HDR10+"
                else -> "Profile $profile"
            }
            MimeTypes.VIDEO_AV1 -> when (profile) {
                CodecProfileLevel.AV1ProfileMain8 -> "Main 8"
                CodecProfileLevel.AV1ProfileMain10 -> "Main 10"
                CodecProfileLevel.AV1ProfileMain10HDR10 -> "Main 10 HDR10"
                CodecProfileLevel.AV1ProfileMain10HDR10Plus -> "Main 10 HDR10+"
                else -> "Profile $profile"
            }
            MimeTypes.VIDEO_DOLBY_VISION -> "DV Profile $profile"
            else -> "Profile $profile"
        }
        return mapped
    }
    return codecs?.takeIf { it.isNotBlank() }
}

internal fun inferBitDepth(
    mimeType: String?,
    profile: Int?,
    lumaBitdepth: Int,
    isHdrTransfer: Boolean,
    codecs: String?,
): Int? {
    if (lumaBitdepth > 0) return lumaBitdepth
    if (profile != null) {
        when (mimeType) {
            MimeTypes.VIDEO_H265 -> when (profile) {
                CodecProfileLevel.HEVCProfileMain10,
                CodecProfileLevel.HEVCProfileMain10HDR10,
                CodecProfileLevel.HEVCProfileMain10HDR10Plus -> return 10
                CodecProfileLevel.HEVCProfileMain,
                CodecProfileLevel.HEVCProfileMainStill -> return 8
            }
            MimeTypes.VIDEO_H264 -> when (profile) {
                CodecProfileLevel.AVCProfileHigh10 -> return 10
                CodecProfileLevel.AVCProfileBaseline,
                CodecProfileLevel.AVCProfileConstrainedBaseline,
                CodecProfileLevel.AVCProfileMain,
                CodecProfileLevel.AVCProfileExtended,
                CodecProfileLevel.AVCProfileHigh,
                CodecProfileLevel.AVCProfileConstrainedHigh -> return 8
            }
            MimeTypes.VIDEO_VP9 -> when (profile) {
                CodecProfileLevel.VP9Profile2,
                CodecProfileLevel.VP9Profile2HDR,
                CodecProfileLevel.VP9Profile2HDR10Plus,
                CodecProfileLevel.VP9Profile3,
                CodecProfileLevel.VP9Profile3HDR,
                CodecProfileLevel.VP9Profile3HDR10Plus -> return 10
                CodecProfileLevel.VP9Profile0,
                CodecProfileLevel.VP9Profile1 -> return 8
            }
            MimeTypes.VIDEO_AV1 -> when (profile) {
                CodecProfileLevel.AV1ProfileMain10,
                CodecProfileLevel.AV1ProfileMain10HDR10,
                CodecProfileLevel.AV1ProfileMain10HDR10Plus -> return 10
                CodecProfileLevel.AV1ProfileMain8 -> return 8
            }
        }
    }
    val c = codecs?.lowercase(Locale.US)
    if (c != null) {
        if (c.startsWith("av01.")) {
            val parts = c.split('.')
            when (parts.getOrNull(3)) {
                "08" -> return 8
                "10" -> return 10
                "12" -> return 12
            }
        } else if (c.startsWith("hvc1.2.") || c.startsWith("hev1.2.")) {
            return 10
        } else if (c.startsWith("hvc1.1.") || c.startsWith("hev1.1.")) {
            return 8
        }
    }
    return if (isHdrTransfer) 10 else null
}

internal fun classifyVideoDecoderFailure(
    errorCode: Int,
    rendererFormatSupport: Int?,
    hasDecoderAttempt: Boolean,
    hardwareDecodersCount: Int,
    anyHwSupportsProfile: Boolean?,
    anyHwSupportsSizeAndRate: Boolean?,
): DecoderFailureKind = when {
    errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ->
        DecoderFailureKind.DECODING_FAILED
    errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
        DecoderFailureKind.CODEC_UNSUPPORTED
    errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
        DecoderFailureKind.RESOLUTION_OR_RATE_EXCEEDED
    rendererFormatSupport == C.FORMAT_UNSUPPORTED_SUBTYPE ||
        rendererFormatSupport == C.FORMAT_UNSUPPORTED_TYPE ->
        DecoderFailureKind.CODEC_UNSUPPORTED
    hardwareDecodersCount == 0 ->
        DecoderFailureKind.CODEC_UNSUPPORTED
    anyHwSupportsProfile == false ->
        DecoderFailureKind.CODEC_UNSUPPORTED
    rendererFormatSupport == C.FORMAT_EXCEEDS_CAPABILITIES ||
        anyHwSupportsSizeAndRate == false ->
        DecoderFailureKind.RESOLUTION_OR_RATE_EXCEEDED
    !hasDecoderAttempt ->
        DecoderFailureKind.CODEC_UNSUPPORTED
    else ->
        DecoderFailureKind.DECODER_INIT_FAILED
}

internal fun evaluateSoftwareFallbackPolicy(
    info: VideoFormatInfo?,
    softwareDecoderNames: List<String>,
    anySoftwareDecoderCompatible: Boolean,
    isAudioError: Boolean,
): SoftwareFallbackEvaluation {
    if (isAudioError) {
        return SoftwareFallbackEvaluation(false, "audio_error")
    }
    if (softwareDecoderNames.isEmpty()) {
        return SoftwareFallbackEvaluation(false, "no_software_decoder_available")
    }
    if (!anySoftwareDecoderCompatible) {
        return SoftwareFallbackEvaluation(false, "software_decoder_incompatible_with_format", softwareDecoderNames)
    }
    if (info == null || info.width <= 0 || info.height <= 0) {
        return SoftwareFallbackEvaluation(false, "unknown_video_dimensions", softwareDecoderNames)
    }
    val highBitDepth = (info.bitDepth ?: 8) >= 10 || info.hdr
    val maxDim = if (highBitDepth) SW_MAX_DIM_HIGH_BIT else SW_MAX_DIM_8BIT
    val maxPixels = if (highBitDepth) SW_MAX_PIXELS_HIGH_BIT else SW_MAX_PIXELS_8BIT
    val maxPps = if (highBitDepth) SW_MAX_PPS_HIGH_BIT else SW_MAX_PPS_8BIT

    val pixels = info.width.toLong() * info.height.toLong()
    if (info.width > maxDim || info.height > maxDim || pixels > maxPixels) {
        return SoftwareFallbackEvaluation(
            viable = false,
            reason = if (highBitDepth) "high_bitdepth_resolution_too_high_for_software" else "resolution_too_high_for_software",
            candidateNames = softwareDecoderNames,
        )
    }
    if (info.frameRate > 0f) {
        val pixelsPerSec = pixels * info.frameRate.toDouble()
        if (pixelsPerSec > maxPps.toDouble()) {
            return SoftwareFallbackEvaluation(
                viable = false,
                reason = "pixel_rate_too_high_for_software",
                candidateNames = softwareDecoderNames,
            )
        }
    }
    return SoftwareFallbackEvaluation(
        viable = true,
        reason = "viable",
        candidateNames = softwareDecoderNames,
    )
}

internal fun extractPrimaryVideoFormat(tracks: Tracks): Format? {
    val videoGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO && it.length > 0 }
    for (group in videoGroups) {
        for (i in 0 until group.length) {
            if (group.isTrackSelected(i)) return group.getTrackFormat(i)
        }
    }
    return videoGroups.firstOrNull()?.getTrackFormat(0)
}

internal fun extractVideoFormatInfo(format: Format): VideoFormatInfo {
    val profileInt = runCatching {
        CodecSpecificDataUtil.getMediaCodecProfileAndLevel(format)
            ?.takeIf { it.isSupportableByMediaCodec }
            ?.profile
    }.getOrNull()
    val color = format.colorInfo
    val lumaBitdepth = color?.lumaBitdepth ?: Format.NO_VALUE
    val hdr = ColorInfo.isTransferHdr(color)
    val width = when {
        format.width > 0 -> format.width
        format.decodedWidth > 0 -> format.decodedWidth
        else -> Format.NO_VALUE
    }
    val height = when {
        format.height > 0 -> format.height
        format.decodedHeight > 0 -> format.decodedHeight
        else -> Format.NO_VALUE
    }
    return VideoFormatInfo(
        mimeType = format.sampleMimeType,
        codecs = format.codecs,
        width = width,
        height = height,
        frameRate = format.frameRate,
        profile = profileName(format.sampleMimeType, profileInt, format.codecs),
        bitDepth = inferBitDepth(format.sampleMimeType, profileInt, lumaBitdepth, hdr, format.codecs),
        hdr = hdr,
    )
}

internal fun inspectSoftwareFallback(
    context: Context,
    format: Format?,
    isAudioError: Boolean,
): SoftwareFallbackEvaluation {
    if (isAudioError) return evaluateSoftwareFallbackPolicy(null, emptyList(), false, isAudioError = true)
    if (format == null) return evaluateSoftwareFallbackPolicy(null, emptyList(), false, isAudioError = false)
    val info = extractVideoFormatInfo(format)
    val candidates = queryDecodersForFormat(format).filter { !it.hardwareAccelerated }
    val names = candidates.map { it.name }
    val compatible = candidates.any { decoder -> isDecoderCompatibleWithFormat(context, decoder, format) }
    val evaluation = evaluateSoftwareFallbackPolicy(
        info = info,
        softwareDecoderNames = names,
        anySoftwareDecoderCompatible = compatible,
        isAudioError = false,
    )
    Log.i(
        DECODER_LOG_TAG,
        "Software fallback evaluation: viable=${evaluation.viable} reason=${evaluation.reason} " +
            "candidates=${evaluation.candidateNames} ${info.logSummary()}",
    )
    return evaluation
}

internal fun analyzePlaybackError(
    context: Context,
    error: PlaybackException,
    fallbackFormat: Format?,
): DecoderErrorReport {
    val exoError = error as? ExoPlaybackException
    val rendererName = exoError?.rendererName
    val format = exoError?.rendererFormat ?: fallbackFormat
    val formatSupport = exoError?.rendererFormatSupport
    val isAudio = format?.sampleMimeType?.let(MimeTypes::isAudio) == true ||
        rendererName?.contains("Audio", ignoreCase = true) == true

    val attempts = collectDecoderAttempts(error)
    if (isAudio) {
        return DecoderErrorReport(
            kind = DecoderFailureKind.AUDIO_DECODER_FAILED,
            errorCode = error.errorCode,
            errorCodeName = error.errorCodeName,
            isAudio = true,
            format = format,
            formatInfo = null,
            audioMimeType = format?.sampleMimeType,
            rendererName = rendererName,
            rendererFormatSupport = formatSupport,
            attempts = attempts,
            hardwareDecodersAvailable = 0,
            softwareDecodersAvailable = 0,
        )
    }

    val info = format?.let(::extractVideoFormatInfo)
    val allDecoders = format?.let(::queryDecodersForFormat).orEmpty()
    val hwDecoders = allDecoders.filter { it.hardwareAccelerated || !it.softwareOnly }
    val swDecoders = allDecoders.filter { !it.hardwareAccelerated }

    val profileInt = format?.let {
        runCatching {
            CodecSpecificDataUtil.getMediaCodecProfileAndLevel(it)
                ?.takeIf { pal -> pal.isSupportableByMediaCodec }
                ?.profile
        }.getOrNull()
    }
    val anyHwSupportsProfile = if (hwDecoders.isEmpty() || format == null) {
        null
    } else if (profileInt != null) {
        hwDecoders.any { decoder ->
            val levels = runCatching { decoder.profileLevels }.getOrNull().orEmpty()
            levels.isEmpty() || levels.any { it.profile == profileInt }
        }
    } else {
        hwDecoders.any { decoder -> runCatching { decoder.isFormatFunctionallySupported(context, format) }.getOrDefault(true) }
    }

    val anyHwSupportsSizeAndRate = if (hwDecoders.isEmpty() || info == null || info.width <= 0 || info.height <= 0) {
        null
    } else {
        val fps = if (info.frameRate > 0f) info.frameRate.toDouble() else MediaCodecInfo.MAX_SUPPORTED_INSTANCES_UNKNOWN.toDouble()
        hwDecoders.any { decoder ->
            runCatching {
                if (info.frameRate > 0f) {
                    decoder.isVideoSizeAndRateSupported(info.width, info.height, fps)
                } else {
                    decoder.isVideoSizeAndRateSupported(info.width, info.height, 0.0)
                }
            }.getOrDefault(true)
        }
    }

    val hasDecoderAttempt = attempts.any { !it.decoderName.isNullOrBlank() }
    val kind = classifyVideoDecoderFailure(
        errorCode = error.errorCode,
        rendererFormatSupport = formatSupport,
        hasDecoderAttempt = hasDecoderAttempt,
        hardwareDecodersCount = hwDecoders.size,
        anyHwSupportsProfile = anyHwSupportsProfile,
        anyHwSupportsSizeAndRate = anyHwSupportsSizeAndRate,
    )

    return DecoderErrorReport(
        kind = kind,
        errorCode = error.errorCode,
        errorCodeName = error.errorCodeName,
        isAudio = false,
        format = format,
        formatInfo = info,
        audioMimeType = null,
        rendererName = rendererName,
        rendererFormatSupport = formatSupport,
        attempts = attempts,
        hardwareDecodersAvailable = hwDecoders.size,
        softwareDecodersAvailable = swDecoders.size,
    )
}

private fun queryDecodersForFormat(format: Format): List<MediaCodecInfo> {
    val result = ArrayList<MediaCodecInfo>()
    val seen = HashSet<String>()
    val mimes = ArrayList<String>(2)
    format.sampleMimeType?.let(mimes::add)
    runCatching { MediaCodecUtil.getAlternativeCodecMimeType(format) }.getOrNull()
        ?.takeIf { it !in mimes }
        ?.let(mimes::add)
    for (mime in mimes) {
        val list = runCatching {
            MediaCodecSelector.DEFAULT.getDecoderInfos(mime, /* requiresSecureDecoder = */ false, /* requiresTunnelingDecoder = */ false)
        }.getOrDefault(emptyList())
        for (info in list) {
            if (seen.add(info.name)) result += info
        }
    }
    return result
}

private fun isDecoderCompatibleWithFormat(
    context: Context,
    decoder: MediaCodecInfo,
    format: Format,
): Boolean {
    if (runCatching { decoder.isFormatSupported(context, format) }.getOrDefault(false)) return true
    val functionallySupported = runCatching { decoder.isFormatFunctionallySupported(context, format) }.getOrDefault(false)
    if (!functionallySupported) return false
    if (format.width <= 0 || format.height <= 0) return true
    val fps = if (format.frameRate > 0f) format.frameRate.toDouble() else 0.0
    return runCatching { decoder.isVideoSizeAndRateSupported(format.width, format.height, fps) }.getOrDefault(false)
}

private fun collectDecoderAttempts(error: PlaybackException): List<DecoderAttempt> {
    val initException = generateSequence<Throwable>(error) { it.cause }
        .take(8)
        .filterIsInstance<MediaCodecRenderer.DecoderInitializationException>()
        .firstOrNull()
        ?: return emptyList()

    val attempts = ArrayList<DecoderAttempt>()
    var cur: MediaCodecRenderer.DecoderInitializationException? = initException
    var guard = 0
    while (cur != null && guard++ < 16) {
        val cause = cur.cause
        val codecDiagnostic = (cause as? MediaCodec.CodecException)?.let { ce ->
            "codecErr=${ce.errorCode} recoverable=${ce.isRecoverable} transient=${ce.isTransient} ${ce.diagnosticInfo}"
        }
        attempts += DecoderAttempt(
            decoderName = cur.codecInfo?.name,
            diagnosticInfo = codecDiagnostic ?: cur.diagnosticInfo,
            causeClass = cause?.javaClass?.simpleName,
            causeMessage = cause?.message,
        )
        cur = cur.fallbackDecoderInitializationException
    }
    return attempts
}

private fun formatSupportName(support: Int?): String = when (support) {
    null -> "none"
    C.FORMAT_HANDLED -> "HANDLED"
    C.FORMAT_EXCEEDS_CAPABILITIES -> "EXCEEDS_CAPABILITIES"
    C.FORMAT_UNSUPPORTED_DRM -> "UNSUPPORTED_DRM"
    C.FORMAT_UNSUPPORTED_SUBTYPE -> "UNSUPPORTED_SUBTYPE"
    C.FORMAT_UNSUPPORTED_TYPE -> "UNSUPPORTED_TYPE"
    else -> support.toString()
}
