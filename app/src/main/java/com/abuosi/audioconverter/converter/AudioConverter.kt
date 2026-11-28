package com.abuosi.audioconverter.converter

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Requisição de conversão: origem e parâmetros do formato de saída. */
data class ConversionRequest(
    /** URI do arquivo de origem (content://); nula apenas em testes unitários JVM. */
    val sourceUri: Uri? = null,
    val sourceName: String,
    val format: OutputFormat,
    /** Taxa de bits escolhida (kbps) — usada por MP3 e WMA. */
    val bitrateKbps: Int? = null,
    /** Profundidade de bits PCM — usada apenas por WAV (16 ou 24). */
    val pcmBitDepth: Int = 16,
)

/** Resultado da conversão. */
sealed interface ConversionResult {
    data class Success(
        val outputUri: Uri,
        val displayName: String,
        val sizeBytes: Long,
    ) : ConversionResult

    data class Failure(
        val message: String,
        val logTail: String? = null,
    ) : ConversionResult

    data object Cancelled : ConversionResult
}

private sealed interface ConversionOutcome {
    data object Finished : ConversionOutcome
    data object Cancelled : ConversionOutcome
    data class Failed(val returnCode: Int, val failStackTrace: String?) : ConversionOutcome
}

/**
 * Motor de conversão baseado no FFmpegKit (fork mantido).
 *
 * A origem pode ser qualquer formato que o FFmpeg consiga decodificar —
 * MP3, M4A/AAC, FLAC, OGG/Opus, WAV, WMA, AMR, 3GP, AAC, AIFF, APE e etc.
 * Arquivos protegidos por DRM (ex.: M4A do iTunes com FairPlay) não conversíveis.
 */
class AudioConverter(private val context: Context) {

    @Volatile
    private var currentSessionId: Long? = null

    /** Cancela a conversão em andamento, se houver. */
    fun cancel() {
        currentSessionId?.let { FFmpegKit.cancel(it) }
    }

    /** Obtém o nome de exibição do arquivo escolhido via SAF. */
    suspend fun queryDisplayName(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    /**
     * Executa a conversão. Reporta progresso (0f..1f) em [onProgress]
     * e devolve um [ConversionResult].
     */
    suspend fun convert(
        request: ConversionRequest,
        onProgress: (Float) -> Unit,
    ): ConversionResult = withContext(Dispatchers.IO) {
        val sourceUri = requireNotNull(request.sourceUri) { "sourceUri" }

        val outputFile = File(
            context.cacheDir,
            "convertido_${System.currentTimeMillis()}.${request.format.extension}",
        )

        // Copia a origem para o cache local. O protocolo saf: do FFmpegKit não
        // suporta seek e falha com "End of file" em alguns aparelhos; com o
        // arquivo em disco o FFmpeg lê, faz seek e detecta o formato normalmente.
        val sourceExtension = request.sourceName.substringAfterLast('.', "bin").lowercase().take(8)
        val localSource = File(context.cacheDir, "origem_${System.currentTimeMillis()}.$sourceExtension")
        try {
            try {
                context.contentResolver.openInputStream(sourceUri)?.use { origem ->
                    localSource.outputStream().use { destino -> origem.copyTo(destino) }
                } ?: throw IOException("InputStream nulo para $sourceUri")
            } catch (e: Exception) {
                return@withContext ConversionResult.Failure(
                    "Não foi possível abrir o arquivo: ${e.message ?: e.javaClass.simpleName}",
                )
            }

            val input = localSource.absolutePath
            val durationMs = probeDurationMs(input)
            val logBuilder = StringBuilder()

            val outcome = runSession(
                arguments = ConversionLogic.buildArguments(input, outputFile, request, ConversionLogic.detectInputFormat(localSource)),
                durationMs = durationMs,
                onProgress = onProgress,
                onLog = { line ->
                    Log.d("FFmpegLog", line)
                    synchronized(logBuilder) {
                        logBuilder.appendLine(line)
                        if (logBuilder.length > MAX_LOG_CHARS) logBuilder.delete(0, logBuilder.length - MAX_LOG_CHARS)
                    }
                },
            )

            when (outcome) {
                is ConversionOutcome.Cancelled -> {
                    outputFile.delete()
                    ConversionResult.Cancelled
                }

                is ConversionOutcome.Failed -> {
                    Log.e("FFmpegLog", "Conversão falhou, returnCode=${outcome.returnCode}, stack=${outcome.failStackTrace}")
                    outputFile.delete()
                    ConversionResult.Failure(
                        message = ConversionLogic.friendlyFailureMessage(request.format),
                        logTail = logTail(logBuilder),
                    )
                }

                is ConversionOutcome.Finished -> {
                    if (!outputFile.exists() || outputFile.length() == 0L) {
                        ConversionResult.Failure(
                            message = ConversionLogic.friendlyFailureMessage(request.format),
                            logTail = logTail(logBuilder),
                        )
                    } else {
                        val saved = runCatching {
                            saveToDownloads(outputFile, ConversionLogic.outputName(request.sourceName, request.format))
                        }.getOrNull()
                        if (saved != null) {
                            val size = outputFile.length()
                            outputFile.delete()
                            ConversionResult.Success(saved, ConversionLogic.outputName(request.sourceName, request.format), size)
                        } else {
                            outputFile.delete()
                            ConversionResult.Failure("Não foi possível salvar o arquivo em Downloads/AudioConverter.", logTail(logBuilder))
                        }
                    }
                }
            }
        } finally {
            localSource.delete()
        }
    }

    // ---------------------------------------------------------------- internals

    private suspend fun runSession(
        arguments: List<String>,
        durationMs: Long,
        onProgress: (Float) -> Unit,
        onLog: (String) -> Unit,
    ): ConversionOutcome = suspendCancellableCoroutine { continuation ->
        val session = FFmpegKit.executeWithArgumentsAsync(
            arguments.toTypedArray(),
            { completedSession: FFmpegSession ->
                currentSessionId = null
                if (continuation.isActive) {
                    val rc = completedSession.returnCode
                    val outcome = when {
                        ReturnCode.isSuccess(rc) -> ConversionOutcome.Finished
                        ReturnCode.isCancel(rc) -> ConversionOutcome.Cancelled
                        else -> ConversionOutcome.Failed(rc.value, completedSession.failStackTrace)
                    }
                    continuation.resume(outcome, null)
                }
            },
            { log -> onLog(log.getMessage() ?: "") },
            { statistics ->
                if (durationMs > 0) {
                    val elapsed = statistics.getTime().toLong()
                    val fraction = (elapsed.toDouble() / durationMs).coerceIn(0.0, 1.0).toFloat()
                    onProgress(fraction)
                } else {
                    onProgress(0f)
                }
            },
        )
        currentSessionId = session.sessionId
        continuation.invokeOnCancellation {
            FFmpegKit.cancel(session.sessionId)
        }
    }

    /** Duração em ms via ffprobe (usada para calcular o progresso). */
    private fun probeDurationMs(input: String): Long = runCatching {
        val session = FFprobeKit.getMediaInformation(input)
        val seconds = session.mediaInformation?.duration?.toDoubleOrNull()
        seconds?.times(1000.0)?.toLong() ?: 0L
    }.getOrDefault(0L)

    private fun logTail(logBuilder: StringBuilder): String? =
        ConversionLogic.logTail(logBuilder.toString())

    /** Copia o arquivo convertido para Downloads/AudioConverter via MediaStore. */
    private fun saveToDownloads(file: File, displayName: String): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeTypeForFileName(displayName))
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/AudioConverter")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IOException("OutputStream nulo")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } catch (e: IOException) {
            runCatching { resolver.delete(uri, null, null) }
            return null
        }
    }

    private fun mimeTypeForFileName(name: String): String =
        OutputFormat.entries.firstOrNull { name.endsWith(".${it.extension}", ignoreCase = true) }
            ?.mimeType ?: "application/octet-stream"

    private companion object {
        const val MAX_LOG_CHARS = 20_000
    }
}
