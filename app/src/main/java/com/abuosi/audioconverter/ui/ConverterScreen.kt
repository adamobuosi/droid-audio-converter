package com.abuosi.audioconverter.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abuosi.audioconverter.UiState
import com.abuosi.audioconverter.converter.ConversionResult
import com.abuosi.audioconverter.converter.OutputFormat
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConverterScreen(
    state: UiState,
    onPickFile: () -> Unit,
    onFormatSelected: (OutputFormat) -> Unit,
    onBitrateSelected: (Int) -> Unit,
    onBitDepthSelected: (Int) -> Unit,
    onConvert: () -> Unit,
    onCancel: () -> Unit,
    onReset: () -> Unit,
    onShare: (UriAlias, String) -> Unit,
    onOpen: (UriAlias, String) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(com.abuosi.audioconverter.R.string.app_name)) },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ---------------- Arquivo de origem ----------------
            SourceFileCard(state = state, onPickFile = onPickFile)

            // ---------------- Formato de saída ----------------
            Text("Formato de saída", style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                OutputFormat.entries.forEachIndexed { index, format ->
                    SegmentedButton(
                        selected = state.format == format,
                        onClick = { onFormatSelected(format) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = OutputFormat.entries.size),
                        enabled = !state.converting,
                    ) {
                        Text(format.label)
                    }
                }
            }

            // ---------------- Taxa de bits (MP3 / WMA) ----------------
            if (state.format.hasBitrate) {
                Text(
                    if (state.format == OutputFormat.MP3) "Taxa de bits (MP3)" else "Taxa de bits (WMA)",
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.format.bitrateOptions.forEach { kbps ->
                        FilterChip(
                            selected = state.bitrateKbps == kbps,
                            onClick = { onBitrateSelected(kbps) },
                            enabled = !state.converting,
                            label = { Text("${kbps} kbps") },
                        )
                    }
                }
                if (state.format == OutputFormat.WMA) {
                    Text(
                        "wmav2 aceita até 192 kbps; para taxas maiores prefira MP3.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // ---------------- Profundidade de bits (WAV) ----------------
            if (state.format == OutputFormat.WAV) {
                Text("Profundidade PCM", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(16, 24).forEach { depth ->
                        FilterChip(
                            selected = state.pcmBitDepth == depth,
                            onClick = { onBitDepthSelected(depth) },
                            enabled = !state.converting,
                            label = { Text("$depth bits") },
                        )
                    }
                }
            }

            Text(
                "Formatos de apoio: MP3, M4A/AAC, FLAC, OGG/Opus, WAV, WMA, AMR, 3GP, AIFF, APE, entre outros de origem.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // ---------------- Botões de ação ----------------
            if (state.converting) {
                ConversionProgressCard(state, onCancel)
            } else {
                ElevatedButton(
                    onClick = onConvert,
                    enabled = state.sourceUri != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                ) {
                    Text("Converter para ${state.format.label}")
                }
            }

            // ---------------- Resultado ----------------
            state.result?.let { result ->
                when (result) {
                    is ConversionResult.Success -> SuccessCard(result, state, onShare, onOpen, onReset)
                    is ConversionResult.Failure -> FailureCard(result)
                    ConversionResult.Cancelled -> Text(
                        "Conversão cancelada.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SourceFileCard(state: UiState, onPickFile: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp),
                )
                Spacer(Modifier.size(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Arquivo de origem", style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = state.sourceName ?: "Nenhum arquivo selecionado",
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            OutlinedButton(onClick = onPickFile, enabled = !state.converting, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.sourceUri == null) "Escolher arquivo" else "Trocar arquivo")
            }
        }
    }
}

@Composable
private fun ConversionProgressCard(state: UiState, onCancel: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.size(12.dp))
                Text(
                    "Convertendo para ${state.format.label}… ",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${(state.progress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) {
                Text("Cancelar")
            }
        }
    }
}

@Composable
private fun SuccessCard(
    result: ConversionResult.Success,
    state: UiState,
    onShare: (UriAlias, String) -> Unit,
    onOpen: (UriAlias, String) -> Unit,
    onReset: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.size(8.dp))
                Text("Concluído!", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "Salvo em Downloads/AudioConverter como\n${result.displayName}" +
                    " (${(result.sizeBytes / 1024.0 / 1024.0).let { "%.1f".format(it) }} MB).",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onShare(result.outputUri, state.format.mimeType, ) }, modifier = Modifier.weight(1f)) {
                    Text("Compartilhar")
                }
                OutlinedButton(onClick = { onOpen(result.outputUri, state.format.mimeType) }, modifier = Modifier.weight(1f)) {
                    Text("Abrir")
                }
            }
            OutlinedButton(onClick = onReset, modifier = Modifier.fillMaxWidth()) {
                Text("Converter outro arquivo")
            }
        }
    }
}

@Composable
private fun FailureCard(result: ConversionResult.Failure) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Falha na conversão", style = MaterialTheme.typography.titleMedium)
            Text(result.message, style = MaterialTheme.typography.bodyMedium)
            if (!result.logTail.isNullOrBlank()) {
                Text(
                    "Detalhes técnicos:",
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    result.logTail,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// Aliases de tipos para deixar a assinatura da tela explícita
typealias UriAlias = android.net.Uri
