package com.abuosi.audioconverter.converter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputFormatTest {

    @Test
    fun `MP3 precisa do codec libmp3lame e mime audio mpeg`() {
        assertEquals("mp3", OutputFormat.MP3.extension)
        assertEquals("audio/mpeg", OutputFormat.MP3.mimeType)
        assertEquals("MP3", OutputFormat.MP3.label)
    }

    @Test
    fun `WMA precisa do mime x-ms-wma`() {
        assertEquals("wma", OutputFormat.WMA.extension)
        assertEquals("audio/x-ms-wma", OutputFormat.WMA.mimeType)
    }

    @Test
    fun `WAV precisa do mime wav`() {
        assertEquals("wav", OutputFormat.WAV.extension)
        assertEquals("audio/wav", OutputFormat.WAV.mimeType)
    }

    @Test
    fun `MP3 e WMA oferecem taxas de bits e WAV não`() {
        assertTrue(OutputFormat.MP3.hasBitrate)
        assertTrue(OutputFormat.WMA.hasBitrate)
        assertFalse(OutputFormat.WAV.hasBitrate)
        assertTrue(OutputFormat.WAV.bitrateOptions.isEmpty())
    }

    @Test
    fun `taxas de bits permitidas estão dentro dos limites documentados`() {
        // MP3: libmp3lame suporta 8k..320k
        OutputFormat.MP3.bitrateOptions.forEach { bitrate ->
            assertTrue(bitrate in 8..320)
        }
        // WMA: wmav2 aceita até ~192 kbps
        OutputFormat.WMA.bitrateOptions.forEach { bitrate ->
            assertTrue(bitrate in 8..192)
        }
    }

    @Test
    fun `bitrate default pertence às opções do formato`() {
        OutputFormat.entries.forEach { format ->
            format.defaultBitrate?.let { default ->
                assertTrue(
                    "Default do ${format.label} deve estar entre as opções",
                    format.bitrateOptions.contains(default),
                )
            } ?: assertFalse(format.hasBitrate)
        }
    }

    @Test
    fun `existem exatamente os três formatos suportados`() {
        assertEquals(listOf(OutputFormat.MP3, OutputFormat.WMA, OutputFormat.WAV), OutputFormat.entries)
    }
}
