package com.abuosi.audioconverter

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.abuosi.audioconverter.converter.AudioConverter
import com.abuosi.audioconverter.converter.ConversionRequest
import com.abuosi.audioconverter.converter.ConversionResult
import com.abuosi.audioconverter.converter.OutputFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val sourceUri: Uri? = null,
    val sourceName: String? = null,
    val format: OutputFormat = OutputFormat.MP3,
    val bitrateKbps: Int = OutputFormat.MP3.defaultBitrate ?: 192,
    val pcmBitDepth: Int = 16,
    val converting: Boolean = false,
    val progress: Float = 0f,
    val result: ConversionResult? = null,
    val outputUri: Uri? = null,
)

class ConverterViewModel(app: Application) : AndroidViewModel(app) {

    private val converter = AudioConverter(app)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun onFilePicked(uri: Uri) {
        viewModelScope.launch {
            val name = converter.queryDisplayName(uri) ?: uri.lastPathSegment?.substringAfterLast('/')
                ?.let { android.net.Uri.decode(it) } ?: "audio"
            _state.update {
                it.copy(
                    sourceUri = uri,
                    sourceName = name,
                    result = null,
                    outputUri = null,
                    progress = 0f,
                )
            }
        }
    }

    fun selectFormat(format: OutputFormat) {
        _state.update {
            it.copy(
                format = format,
                bitrateKbps = it.bitrateKbps
                    .takeIf { bitrate -> format.bitrateOptions.contains(bitrate) }
                    ?: format.defaultBitrate ?: 192,
                result = null,
                outputUri = null,
            )
        }
    }

    fun selectBitrate(kbps: Int) = _state.update { it.copy(bitrateKbps = kbps, result = null, outputUri = null) }

    fun selectBitDepth(depth: Int) = _state.update { it.copy(pcmBitDepth = depth, result = null, outputUri = null) }

    fun convert() {
        val current = _state.value
        val uri = current.sourceUri ?: return
        if (current.converting) return

        _state.update { it.copy(converting = true, progress = 0f, result = null, outputUri = null) }

        viewModelScope.launch {
            val request = ConversionRequest(
                sourceUri = uri,
                sourceName = current.sourceName ?: "audio",
                format = current.format,
                bitrateKbps = if (current.format.hasBitrate) current.bitrateKbps else null,
                pcmBitDepth = current.pcmBitDepth,
            )
            val result = converter.convert(request) { fraction ->
                _state.update { it.copy(progress = fraction) }
            }
            _state.update {
                it.copy(
                    converting = false,
                    progress = if (result is ConversionResult.Success) 1f else it.progress,
                    result = result,
                    outputUri = (result as? ConversionResult.Success)?.outputUri,
                )
            }
        }
    }

    /** Cancela a conversão em andamento (o resultado chega como [ConversionResult.Cancelled]). */
    fun cancelConversion() {
        converter.cancel()
    }

    /** Limpa a seleção e o resultado para começar de novo. */
    fun reset() {
        _state.update { current ->
            UiState(
                format = current.format,
                bitrateKbps = current.bitrateKbps,
                pcmBitDepth = current.pcmBitDepth,
            )
        }
    }
}
