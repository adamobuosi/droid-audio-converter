package com.abuosi.audioconverter.converter

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversionLogicTest {

    private fun request(
        format: OutputFormat,
        bitrate: Int? = null,
        pcmDepth: Int = 16,
    ) = ConversionRequest(
        sourceName = "origem",
        format = format,
        bitrateKbps = bitrate,
        pcmBitDepth = pcmDepth,
    )

    // ------------------------------------------------------------- buildArguments

    @Test
    fun `argumentos MP3 incluem codec e bitrate`() {
        val args = ConversionLogic.buildArguments(
            input = "saf:conteudo",
            output = File("/tmp/out.mp3"),
            request = request(OutputFormat.MP3, bitrate = 320),
        )
        assertEquals(
            listOf("-y", "-hide_banner", "-i", "saf:conteudo", "-vn", "-map_metadata", "0",
                "-c:a", "libmp3lame", "-b:a", "320k", "/tmp/out.mp3"),
            args,
        )
    }

    @Test
    fun `argumentos MP3 sem bitrate omitiem flag -b a`() {
        val args = ConversionLogic.buildArguments(
            input = "saf:conteudo",
            output = File("/tmp/out.mp3"),
            request = request(OutputFormat.MP3, bitrate = null),
        )
        assertFalse(args.contains("-b:a"))
    }

    @Test
    fun `inputFormat forçado vem antes do -i`() {
        val args = ConversionLogic.buildArguments(
            input = "saf:conteudo",
            output = File("/tmp/out.mp3"),
            request = request(OutputFormat.MP3, bitrate = 192),
            inputFormat = "aac",
        )
        assertTrue(args.containsSequence(listOf("-f", "aac", "-i", "saf:conteudo")))
    }

    @Test
    fun `inputFormat nulo não insere flag -f`() {
        val args = ConversionLogic.buildArguments(
            input = "saf:conteudo",
            output = File("/tmp/out.mp3"),
            request = request(OutputFormat.MP3, bitrate = 192),
            inputFormat = null,
        )
        assertFalse(args.contains("-f"))
    }

    // ---------------------------------------------------------- detectInputFormat

    @Test
    fun `detectInputFormat reconhece stream ADTS`() {
        val file = File.createTempFile("teste", ".m4a").apply { deleteOnExit() }
        file.writeBytes(byteArrayOf(0xff.toByte(), 0xf1.toByte(), 0x4c.toByte(), 0x80.toByte(), 0x56.toByte(), 0x3f.toByte()) + ByteArray(32))
        assertEquals("aac", ConversionLogic.detectInputFormat(file))
    }

    @Test
    fun `detectInputFormat ignora MP4 real`() {
        val file = File.createTempFile("teste", ".m4a").apply { deleteOnExit() }
        file.writeBytes(
            byteArrayOf(0x00, 0x00, 0x00, 0x18) + "ftypM4A ".toByteArray() + ByteArray(16),
        )
        assertNull(ConversionLogic.detectInputFormat(file))
    }

    @Test
    fun `detectInputFormat ignora WAV e MP3`() {
        val wav = File.createTempFile("teste", ".wav").apply { deleteOnExit() }
        wav.writeBytes("RIFF".toByteArray() + ByteArray(32))
        assertNull(ConversionLogic.detectInputFormat(wav))

        val mp3 = File.createTempFile("teste", ".mp3").apply { deleteOnExit() }
        mp3.writeBytes("ID3".toByteArray() + ByteArray(32))
        assertNull(ConversionLogic.detectInputFormat(mp3))
    }

    @Test
    fun `argumentos WMA incluem codec wmav2`() {
        val args = ConversionLogic.buildArguments(
            input = "saf:conteudo",
            output = File("/tmp/out.wma"),
            request = request(OutputFormat.WMA, bitrate = 128),
        )
        assertTrue(args.containsSequence(listOf("-c:a", "wmav2", "-b:a", "128k")))
    }

    @Test
    fun `argumentos WAV padrao usa pcm 16 bits`() {
        val args = ConversionLogic.buildArguments(
            input = "saf:conteudo",
            output = File("/tmp/out.wav"),
            request = request(OutputFormat.WAV),
        )
        assertTrue(args.containsSequence(listOf("-c:a", "pcm_s16le")))
        assertFalse(args.contains("-b:a"))
    }

    @Test
    fun `argumentos WAV de 24 bits usa pcm_s24le`() {
        val args = ConversionLogic.buildArguments(
            input = "saf:conteudo",
            output = File("/tmp/out.wav"),
            request = request(OutputFormat.WAV, pcmDepth = 24),
        )
        assertTrue(args.containsSequence(listOf("-c:a", "pcm_s24le")))
    }

    @Test
    fun `argumentos sempre descartam video e copiam metadados`() {
        val args = ConversionLogic.buildArguments(
            input = "saf:x",
            output = File("/tmp/out.mp4"),
            request = request(OutputFormat.MP3, bitrate = 192),
        )
        assertTrue(args.contains("-vn"))
        assertEquals("0", args[args.indexOf("-map_metadata") + 1])
        assertEquals("/tmp/out.mp4", args.last())
        assertEquals("saf:x", args[args.indexOf("-i") + 1])
    }

    // ---------------------------------------------------------------- outputName

    @Test
    fun `nome de saida troca extensao e mantem base`() {
        assertEquals("musica.mp3", ConversionLogic.outputName("musica.m4a", OutputFormat.MP3))
        assertEquals("podcast.wma", ConversionLogic.outputName("podcast.OGG", OutputFormat.WMA))
        assertEquals("gravacao.wav", ConversionLogic.outputName("gravacao.flac", OutputFormat.WAV))
    }

    @Test
    fun `arquivo sem extensao recebe a extensao do formato`() {
        assertEquals("banda-2026.mp3", ConversionLogic.outputName("banda-2026", OutputFormat.MP3))
    }

    @Test
    fun `caracteres ilegais sao substituidos por underline`() {
        assertEquals("_a_b_.mp3", ConversionLogic.outputName("/a<b>.mp3", OutputFormat.MP3))
        assertEquals("a__b__c_d_e.mp3", ConversionLogic.outputName("a:<b>\\c|d*e.mp3", OutputFormat.MP3))
    }

    @Test
    fun `nome vazio cai no fallback audio`() {
        assertEquals("audio.mp3", ConversionLogic.outputName("", OutputFormat.MP3))
        assertEquals("audio.wma", ConversionLogic.outputName("   ", OutputFormat.WMA))
        assertEquals("audio.wav", ConversionLogic.outputName(".wav", OutputFormat.WAV))
    }

    @Test
    fun `nome com multiplos pontos mantem base completa`() {
        assertEquals(
            "minha.musica.favorita.mp3",
            ConversionLogic.outputName("minha.musica.favorita.m4a", OutputFormat.MP3),
        )
    }

    // ------------------------------------------------------ friendlyFailureMessage

    @Test
    fun `mensagem de falha cita o formato e menciona DRM`() {
        val message = ConversionLogic.friendlyFailureMessage(OutputFormat.MP3)
        assertTrue(message.contains("MP3"))
        assertTrue(message.lowercase().contains("drm"))
    }

    // ------------------------------------------------------------------ logTail

    @Test
    fun `log vazia ou em branco retorna null`() {
        assertNull(ConversionLogic.logTail(""))
        assertNull(ConversionLogic.logTail(" \n \n"))
    }

    @Test
    fun `log curto retorna o texto inteiro`() {
        val log = "linha 1\nlinha 2\nlinha 3"
        assertEquals(log, ConversionLogic.logTail(log))
    }

    @Test
    fun `log longo é truncado para as ultimas linhas`() {
        val log = (1..30).joinToString("\n") { "linha $it" }
        val tail = ConversionLogic.logTail(log)
        assertEquals(12, tail!!.lines().size)
        assertTrue(tail.endsWith("linha 30"))
        assertFalse(tail.contains("linha 1\n"))
    }

    private fun <T> List<T>.containsSequence(sequence: List<T>): Boolean {
        if (sequence.isEmpty()) return true
        return asSequence()
            .windowed(sequence.size)
            .any { it == sequence }
    }
}
