package com.example.vr180.subtitle

import com.example.vr180.source.matchSubtitleStemIndex
import com.example.vr180.source.stripExtension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SrtParserTest {

    @Test
    fun parsesBasicSingleCue() {
        val srt = """
            1
            00:00:01,500 --> 00:00:04,250
            Hello world
        """.trimIndent()
        assertEquals(
            listOf(SubtitleCue(1_500L, 4_250L, "Hello world")),
            SrtParser.parse(srt),
        )
    }

    @Test
    fun parsesMultipleCues() {
        val srt = """
            1
            00:00:01,000 --> 00:00:03,000
            First line

            2
            00:01:02,050 --> 00:01:05,100
            Second line

            3
            01:02:03,004 --> 01:02:06,000
            Third line
        """.trimIndent()
        val cues = SrtParser.parse(srt)
        assertEquals(3, cues.size)
        assertEquals(SubtitleCue(1_000L, 3_000L, "First line"), cues[0])
        assertEquals(SubtitleCue(62_050L, 65_100L, "Second line"), cues[1])
        assertEquals(SubtitleCue(3_723_004L, 3_726_000L, "Third line"), cues[2])
    }

    @Test
    fun stripsFormattingAndAlignmentTags() {
        val srt = """
            1
            00:00:00,000 --> 00:00:02,000
            {\an8}<i>Italic</i> <b>Bold</b> <u>Under</u>
        """.trimIndent()
        assertEquals(
            listOf(SubtitleCue(0L, 2_000L, "Italic Bold Under")),
            SrtParser.parse(srt),
        )
    }

    @Test
    fun acceptsDotMillisecondSeparator() {
        val srt = """
            1
            00:00:10.500 --> 00:00:12.750
            Dot timestamp
        """.trimIndent()
        assertEquals(
            listOf(SubtitleCue(10_500L, 12_750L, "Dot timestamp")),
            SrtParser.parse(srt),
        )
    }

    @Test
    fun returnsEmptyListOnBlankOrMalformedText() {
        assertTrue(SrtParser.parse("").isEmpty())
        assertTrue(SrtParser.parse("   \n\r\n  ").isEmpty())
        assertTrue(SrtParser.parse("not an srt file\njust random text").isEmpty())
    }

    @Test
    fun skipsInvalidCuesWithStartGreaterOrEqualEnd() {
        val srt = """
            1
            00:00:05,000 --> 00:00:05,000
            Zero duration

            2
            00:00:08,000 --> 00:00:06,000
            Reversed

            3
            00:00:10,000 --> 00:00:12,000
            Valid cue
        """.trimIndent()
        assertEquals(
            listOf(SubtitleCue(10_000L, 12_000L, "Valid cue")),
            SrtParser.parse(srt),
        )
    }

    @Test
    fun handlesUtf8Bom() {
        val srt = "\uFEFF1\n00:00:01,000 --> 00:00:02,000\nOlá, ação!"
        assertEquals(
            listOf(SubtitleCue(1_000L, 2_000L, "Olá, ação!")),
            SrtParser.parse(srt),
        )
    }

    @Test
    fun joinsMultiLineCuesWithNewline() {
        val srt = """
            1
            00:00:01,000 --> 00:00:04,000
            Line one
            Line two
            Line three
        """.trimIndent()
        assertEquals(
            listOf(SubtitleCue(1_000L, 4_000L, "Line one\nLine two\nLine three")),
            SrtParser.parse(srt),
        )
    }

    @Test
    fun supportsCrLfAndCrLineEndings() {
        val crlf = "1\r\n00:00:01,000 --> 00:00:02,000\r\nAlpha\r\nBeta\r\n\r\n2\r\n00:00:03,000 --> 00:00:04,000\r\nGamma\r\n"
        val cr = "1\r00:00:01,000 --> 00:00:02,000\rDelta"
        assertEquals(
            listOf(
                SubtitleCue(1_000L, 2_000L, "Alpha\nBeta"),
                SubtitleCue(3_000L, 4_000L, "Gamma"),
            ),
            SrtParser.parse(crlf),
        )
        assertEquals(
            listOf(SubtitleCue(1_000L, 2_000L, "Delta")),
            SrtParser.parse(cr),
        )
    }

    @Test
    fun matchesAnyVideoTitleIgnoringCaseVariantAndUnicodeForm() {
        assertEquals("Avatar_4K", stripExtension("Avatar_4K.mkv"))
        assertEquals("The.Matrix.1999.1080p", stripExtension("The.Matrix.1999.1080p.mp4"))

        // Exact video stem (with _4K) takes priority over grouped base stem
        val stems = listOf("Avatar_4K", "Avatar")
        assertEquals(0, matchSubtitleStemIndex("Avatar_4K.srt", stems))
        assertEquals(0, matchSubtitleStemIndex("avatar_4k.SRT", stems))
        assertEquals(1, matchSubtitleStemIndex("Avatar.srt", stems))
        assertEquals(-1, matchSubtitleStemIndex("OtherMovie.srt", stems))
        assertEquals(-1, matchSubtitleStemIndex("Avatar_4K.txt", stems))

        // Accented titles with NFC vs NFD Unicode normalization
        val nfc = "A\u00E7\u00E3o 2026"
        val nfd = "Ac\u0327a\u0303o 2026.SRT"
        assertEquals(0, matchSubtitleStemIndex(nfd, listOf(nfc)))
    }
}
