package com.abuosi.audioconverter.converter

import java.io.File

/**
 * Lógica pura de conversão — sem dependências de Android — para facilitar os
 * testes unitários e manter o [AudioConverter] focado apenas em I/O.
 */
internal object ConversionLogic {

    /** Monta os argumentos do FFmpeg para a requisição de conversão. */
    fun buildArguments(
        input: String,
        output: File,
        request: ConversionRequest,
        inputFormat: String? = null,
    ): List<String> = buildList {
        add("-y") // sobrescreve o arquivo temporário de saída
        add("-hide_banner")
        // Força o demuxer de entrada quando a detecção automática é pouco confiável
        // (ex.: stream AAC cru salvo com extensão .m4a — o ffmpeg tende a tentar MP4)
        inputFormat?.let { add("-f"); add(it) }
        add("-i"); add(input)
        add("-vn") // descarta vídeo/arte de capa
        add("-map_metadata"); add("0") // mantém título, artista e etc. quando possível
        when (request.format) {
            OutputFormat.MP3 -> {
                add("-c:a"); add("libmp3lame")
                request.bitrateKbps?.let { add("-b:a"); add("${it}k") }
            }

            OutputFormat.WMA -> {
                add("-c:a"); add("wmav2")
                request.bitrateKbps?.let { add("-b:a"); add("${it}k") }
            }

            OutputFormat.WAV -> {
                add("-c:a")
                add(if (request.pcmBitDepth == 24) "pcm_s24le" else "pcm_s16le")
            }
        }
        add(output.absolutePath)
    }

    /**
     * Deriva o nome de saída do nome de origem: troca a extensão e sanitiza
     * caracteres ilegais para nomes de arquivo no Android/MediaStore.
     */
    fun outputName(sourceName: String, format: OutputFormat): String {
        val base = sourceName
            .substringBeforeLast('.')
            .replace(Regex("[/\\\\:*?\"<>|]"), "_")
            .trim()
            .ifBlank { "audio" }
        return "$base.${format.extension}"
    }

    /**
     * Detecta o demuxer de entrada pelo conteúdo dos primeiros bytes do arquivo,
     * evitando a detecção por extensão do FFmpeg, que erra em arquivos gravados
     * com a extensão errada (ex.: stream AAC/ADTS cru salvo como .m4a).
     *
     * Retorna "aac" para streams ADTS crus, ou null para deixar o FFmpeg detectar.
     */
    fun detectInputFormat(file: File): String? = runCatching {
        java.io.RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(12)
            val read = raf.read(header)
            if (read >= 2 && header[0] == 0xff.toByte() && (header[1].toInt() and 0xf0) == 0xf0) {
                "aac" // syncword ADTS: stream AAC cru
            } else {
                null // MP4/M4A real, WAV, MP3 e etc. — detecção automática funciona
            }
        }
    }.getOrNull()

    /** Mensagem amigável apresentada ao usuário quando a conversão falha. */
    fun friendlyFailureMessage(format: OutputFormat): String =
        "A conversão para ${format.label} falhou. Verifique se o arquivo não está " +
            "corrompido ou protegido por DRM (alguns .m4a do iTunes/Apple Music) e tente novamente."

    /** Últimas linhas do log do FFmpeg (para diagnóstico de erros na UI). */
    fun logTail(text: String, maxLines: Int = 12): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val lines = trimmed.lines()
        return if (lines.size <= maxLines) trimmed else lines.takeLast(maxLines).joinToString("\n")
    }
}
