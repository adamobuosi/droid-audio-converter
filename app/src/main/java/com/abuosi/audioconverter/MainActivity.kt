package com.abuosi.audioconverter

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abuosi.audioconverter.converter.OutputFormat
import com.abuosi.audioconverter.converter.ConversionResult
import com.abuosi.audioconverter.ui.AppTheme
import com.abuosi.audioconverter.ui.ConverterScreen

class MainActivity : ComponentActivity() {

    private val viewModel: ConverterViewModel by viewModels()

    private val pickAudio = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        uri?.let { viewModel.onFilePicked(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingSend(intent)

        enableEdgeToEdge()
        setContent {
            AppTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                ConverterScreen(
                    state = state,
                    onPickFile = ::launchFilePicker,
                    onFormatSelected = viewModel::selectFormat,
                    onBitrateSelected = viewModel::selectBitrate,
                    onBitDepthSelected = viewModel::selectBitDepth,
                    onConvert = viewModel::convert,
                    onCancel = viewModel::cancelConversion,
                    onReset = viewModel::reset,
                    onShare = ::shareOutput,
                    onOpen = ::openOutput,
                )
            }
        }
    }

    /** Fluxo "Compartilhar" do sistema (extrai o intent SEND do compartilhamento Android). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingSend(intent)
    }

    private fun handleIncomingSend(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            val uri = intent.getParcelableExtraCompat(Intent.EXTRA_STREAM)
            if (uri != null) viewModel.onFilePicked(uri)
        }
    }

    private fun Intent.getParcelableExtraCompat(name: String): Uri? =
        androidx.core.content.IntentCompat.getParcelableExtra(this, name, Uri::class.java)

    private fun launchFilePicker() {
        // "audio/*" cobre maioria dos formatos; application/ogg cobre .ogg/.opus mal rotulados
        pickAudio.launch(arrayOf("audio/*", "application/ogg"))
    }

    private fun shareOutput(uri: Uri, mimeType: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Compartilhar áudio"))
    }

    private fun openOutput(uri: Uri, mimeType: String) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(intent) }
    }
}
