package com.example.vr180.source

import com.example.vr180.subtitle.SrtParser
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream

class SecurityGuardsTest {

    @Test fun smbPathAllowsValidRelativePaths() {
        assertEquals("", SecurityGuards.sanitizeSmbRelativePath(""))
        assertEquals("", SecurityGuards.sanitizeSmbRelativePath("/"))
        assertEquals("VR\\2026\\trip_8K.mp4", SecurityGuards.sanitizeSmbRelativePath("/VR/2026/trip_8K.mp4"))
        assertEquals("folder\\sub\\movie.srt", SecurityGuards.sanitizeSmbRelativePath("folder\\sub//movie.srt"))
    }

    @Test fun smbPathRejectsTraversalControlAndDriveLetters() {
        assertThrows(IllegalArgumentException::class.java) {
            SecurityGuards.sanitizeSmbRelativePath("../secret.txt")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SecurityGuards.sanitizeSmbRelativePath("movies/../../etc/passwd")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SecurityGuards.sanitizeSmbRelativePath("movies\\..\\secret")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SecurityGuards.sanitizeSmbRelativePath("movies/./file.mp4")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SecurityGuards.sanitizeSmbRelativePath("C:\\Windows\\win.ini")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SecurityGuards.sanitizeSmbRelativePath("video\u0000.mp4")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SecurityGuards.sanitizeSmbRelativePath("video\nfake.mp4")
        }
    }

    @Test fun localFileNameRejectsSeparatorsAndTraversal() {
        assertEquals("movie.vr180.json", SecurityGuards.validateLocalFileName("movie.vr180.json"))
        assertThrows(IllegalArgumentException::class.java) { SecurityGuards.validateLocalFileName("") }
        assertThrows(IllegalArgumentException::class.java) { SecurityGuards.validateLocalFileName("..") }
        assertThrows(IllegalArgumentException::class.java) { SecurityGuards.validateLocalFileName("a/b.json") }
        assertThrows(IllegalArgumentException::class.java) { SecurityGuards.validateLocalFileName("a\\b.json") }
        assertThrows(IllegalArgumentException::class.java) { SecurityGuards.validateLocalFileName("bad\r\n.json") }
    }

    @Test fun readBoundedBytesStopsWhenLimitExceeded() {
        val exact = ByteArray(100) { 0x41 }
        assertArrayEquals(exact, SecurityGuards.readBoundedBytes(ByteArrayInputStream(exact), 100))

        val tooBig = ByteArray(101) { 0x42 }
        assertNull(SecurityGuards.readBoundedBytes(ByteArrayInputStream(tooBig), 100))
    }

    @Test fun sanitizeLogValueStripsNewlinesAndControls() {
        assertEquals("safe line  injected", SecurityGuards.sanitizeLogValue("safe line\r\ninjected"))
    }

    @Test fun srtParserRejectsOversizedInputSafely() {
        val huge = "a".repeat(4 * 1024 * 1024 + 10)
        assertEquals(emptyList<Any>(), SrtParser.parse(huge))
    }
}
