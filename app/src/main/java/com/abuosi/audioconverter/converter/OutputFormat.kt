package com.abuosi.audioconverter.converter

/**
 * Formatos de saída suportados pelo conversor.
 */
enum class OutputFormat(
    val extension: String,
    val mimeType: String,
    val label: String,
    /** Taxas de bits (kbps) oferecidas; vazio para WAV (PCM não tem taxa de bits). */
    val bitrateOptions: List<Int>,
    val defaultBitrate: Int?
) {
    MP3("mp3", "audio/mpeg", "MP3", listOf(128, 192, 256, 320), 192),
    WMA("wma", "audio/x-ms-wma", "WMA", listOf(96, 128, 160, 192), 128),
    WAV("wav", "audio/wav", "WAV", emptyList(), null);

    val hasBitrate: Boolean get() = bitrateOptions.isNotEmpty()
}
