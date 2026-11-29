package com.example.vr180.player

import android.media.MediaCodecInfo.CodecProfileLevel
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DecoderDiagnosticsTest {

    private data class FakeCodec(
        val name: String,
        val hw: Boolean,
        val swOnly: Boolean,
    )

    @Test
    fun selectsHardwareAndHybridBeforeExcludingSoftware() {
        val all = listOf(
            FakeCodec("c2.qti.hevc.decoder", hw = true, swOnly = false),
            FakeCodec("c2.vendor.hevc.hybrid", hw = false, swOnly = false),
            FakeCodec("c2.android.hevc.decoder", hw = false, swOnly = true),
            FakeCodec("OMX.qcom.video.decoder.hevc", hw = true, swOnly = false),
        )

        val hwFirst = selectVideoDecoderCandidates(
            all = all,
            isHardware = { it.hw },
            isSoftwareOnly = { it.swOnly },
            allowSoftwareFallback = false,
        )
        assertEquals(
            listOf("c2.qti.hevc.decoder", "OMX.qcom.video.decoder.hevc", "c2.vendor.hevc.hybrid"),
            hwFirst.map { it.name },
        )

        val swFallback = selectVideoDecoderCandidates(
            all = all,
            isHardware = { it.hw },
            isSoftwareOnly = { it.swOnly },
            allowSoftwareFallback = true,
        )
        assertEquals(
            listOf("c2.vendor.hevc.hybrid", "c2.android.hevc.decoder"),
            swFallback.map { it.name },
        )
    }

    @Test
    fun infersProfileBitDepthAndFormatsSummary() {
        assertEquals("HEVC", codecShortName(MimeTypes.VIDEO_H265))
        assertEquals("H.264", codecShortName(MimeTypes.VIDEO_H264))
        assertEquals("AV1", codecShortName(MimeTypes.VIDEO_AV1))
        assertEquals("VP9", codecShortName(MimeTypes.VIDEO_VP9))

        assertEquals("Main 10", profileName(MimeTypes.VIDEO_H265, CodecProfileLevel.HEVCProfileMain10, null))
        assertEquals("High 10", profileName(MimeTypes.VIDEO_H264, CodecProfileLevel.AVCProfileHigh10, null))
        assertEquals(10, inferBitDepth(MimeTypes.VIDEO_H265, CodecProfileLevel.HEVCProfileMain10, Format.NO_VALUE, false, null))
        assertEquals(8, inferBitDepth(MimeTypes.VIDEO_H264, CodecProfileLevel.AVCProfileHigh, Format.NO_VALUE, false, null))
        assertEquals(10, inferBitDepth(MimeTypes.VIDEO_AV1, null, Format.NO_VALUE, false, "av01.0.12M.10"))
        assertEquals(12, inferBitDepth(MimeTypes.VIDEO_AV1, null, Format.NO_VALUE, false, "av01.2.12M.12"))
        assertEquals(10, inferBitDepth(MimeTypes.VIDEO_H265, null, Format.NO_VALUE, isHdrTransfer = true, codecs = null))
        assertEquals(10, inferBitDepth(MimeTypes.VIDEO_H265, CodecProfileLevel.HEVCProfileMain, lumaBitdepth = 10, isHdrTransfer = false, codecs = null))

        val info = VideoFormatInfo(
            mimeType = MimeTypes.VIDEO_H265,
            codecs = "hvc1.2.4.L183.90",
            width = 7680,
            height = 3840,
            frameRate = 59.94f,
            profile = "Main 10",
            bitDepth = 10,
            hdr = true,
        )
        assertEquals("HEVC Main 10 7680×3840 59.94fps", info.shortSummary())
        assertTrue(info.logSummary().contains("codec=HEVC"))
        assertTrue(info.logSummary().contains("res=7680x3840"))
        assertTrue(info.logSummary().contains("fps=59.94"))
        assertTrue(info.logSummary().contains("profile=Main 10"))
        assertTrue(info.logSummary().contains("bitDepth=10bit"))
    }

    @Test
    fun classifiesCodecResolutionAndInitFailuresSpecifically() {
        // No hardware decoders for this codec -> codec unsupported
        assertEquals(
            DecoderFailureKind.CODEC_UNSUPPORTED,
            classifyVideoDecoderFailure(
                errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                rendererFormatSupport = C.FORMAT_UNSUPPORTED_SUBTYPE,
                hasDecoderAttempt = false,
                hardwareDecodersCount = 0,
                anyHwSupportsProfile = null,
                anyHwSupportsSizeAndRate = null,
            ),
        )

        // Hardware decoder exists but doesn't support profile (e.g. 10-bit High 10) -> codec unsupported
        assertEquals(
            DecoderFailureKind.CODEC_UNSUPPORTED,
            classifyVideoDecoderFailure(
                errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                rendererFormatSupport = C.FORMAT_EXCEEDS_CAPABILITIES,
                hasDecoderAttempt = true,
                hardwareDecodersCount = 1,
                anyHwSupportsProfile = false,
                anyHwSupportsSizeAndRate = true,
            ),
        )

        // Hardware decoder supports codec/profile but rejects resolution/FPS -> resolution exceeded
        assertEquals(
            DecoderFailureKind.RESOLUTION_OR_RATE_EXCEEDED,
            classifyVideoDecoderFailure(
                errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                rendererFormatSupport = C.FORMAT_EXCEEDS_CAPABILITIES,
                hasDecoderAttempt = true,
                hardwareDecodersCount = 1,
                anyHwSupportsProfile = true,
                anyHwSupportsSizeAndRate = false,
            ),
        )

        // Hardware decoder supports codec, profile, and size/rate, yet init fails -> decoder init failed
        assertEquals(
            DecoderFailureKind.DECODER_INIT_FAILED,
            classifyVideoDecoderFailure(
                errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                rendererFormatSupport = C.FORMAT_HANDLED,
                hasDecoderAttempt = true,
                hardwareDecodersCount = 1,
                anyHwSupportsProfile = true,
                anyHwSupportsSizeAndRate = true,
            ),
        )

        // Runtime decode failure
        assertEquals(
            DecoderFailureKind.DECODING_FAILED,
            classifyVideoDecoderFailure(
                errorCode = PlaybackException.ERROR_CODE_DECODING_FAILED,
                rendererFormatSupport = C.FORMAT_HANDLED,
                hasDecoderAttempt = true,
                hardwareDecodersCount = 1,
                anyHwSupportsProfile = true,
                anyHwSupportsSizeAndRate = true,
            ),
        )
    }

    @Test
    fun evaluatesSoftwareFallbackViabilitySafely() {
        val sw = listOf("c2.android.av1.decoder")

        // 1080p60 8-bit: viable
        val hd60 = VideoFormatInfo(MimeTypes.VIDEO_AV1, null, 1920, 1080, 60f, "Main 8", 8, false)
        assertTrue(evaluateSoftwareFallbackPolicy(hd60, sw, anySoftwareDecoderCompatible = true, isAudioError = false).viable)

        // 4K 30fps 8-bit (Cinema 2D / 4K VR180): viable
        val uhd30 = VideoFormatInfo(MimeTypes.VIDEO_H265, null, 3840, 2160, 30f, "Main", 8, false)
        assertTrue(evaluateSoftwareFallbackPolicy(uhd30, sw, anySoftwareDecoderCompatible = true, isAudioError = false).viable)

        // 4K 60fps: pixel rate too high for CPU software decoding
        val uhd60 = uhd30.copy(frameRate = 60f)
        assertFalse(evaluateSoftwareFallbackPolicy(uhd60, sw, anySoftwareDecoderCompatible = true, isAudioError = false).viable)

        // 8K VR180: resolution too high for software decoding
        val vr8k = VideoFormatInfo(MimeTypes.VIDEO_H265, null, 7680, 3840, 30f, "Main", 8, false)
        assertFalse(evaluateSoftwareFallbackPolicy(vr8k, sw, anySoftwareDecoderCompatible = true, isAudioError = false).viable)

        // 1080p60 10-bit: viable
        val hd10bit = VideoFormatInfo(MimeTypes.VIDEO_H265, null, 1920, 1080, 60f, "Main 10", 10, false)
        assertTrue(evaluateSoftwareFallbackPolicy(hd10bit, sw, anySoftwareDecoderCompatible = true, isAudioError = false).viable)

        // 4K 10-bit: too heavy for mobile software decoding
        val uhd10bit = VideoFormatInfo(MimeTypes.VIDEO_H265, null, 3840, 2160, 30f, "Main 10", 10, true)
        assertFalse(evaluateSoftwareFallbackPolicy(uhd10bit, sw, anySoftwareDecoderCompatible = true, isAudioError = false).viable)

        // Unavailable or incompatible software decoder, or audio error -> rejected
        assertFalse(evaluateSoftwareFallbackPolicy(hd60, emptyList(), anySoftwareDecoderCompatible = false, isAudioError = false).viable)
        assertFalse(evaluateSoftwareFallbackPolicy(hd60, sw, anySoftwareDecoderCompatible = false, isAudioError = false).viable)
        assertFalse(evaluateSoftwareFallbackPolicy(hd60, sw, anySoftwareDecoderCompatible = true, isAudioError = true).viable)
    }
}
