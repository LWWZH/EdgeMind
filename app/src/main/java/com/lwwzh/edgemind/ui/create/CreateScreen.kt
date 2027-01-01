package com.lwwzh.edgemind.ui.create

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.inference.SdEngineState
import com.lwwzh.edgemind.core.inference.SdGenerationRequest
import com.lwwzh.edgemind.core.inference.SdSampler
import com.lwwzh.edgemind.core.model.AttachmentRef
import com.lwwzh.edgemind.ui.ModelsSection
import java.io.File

private data class SizePreset(val label: String, val width: Int, val height: Int)

private val SIZE_PRESETS = listOf(
    SizePreset("512 × 512", 512, 512),
    SizePreset("640 × 640", 640, 640),
    SizePreset("768 × 512", 768, 512),
    SizePreset("512 × 768", 512, 768),
    SizePreset("768 × 768", 768, 768),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateScreen(
    viewModel: CreateViewModel,
    onOpenModels: (ModelsSection) -> Unit,
    onSaveToChat: (content: String, attachment: AttachmentRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prompt by viewModel.prompt.collectAsStateWithLifecycle()
    val negativePrompt by viewModel.negativePrompt.collectAsStateWithLifecycle()
    val width by viewModel.width.collectAsStateWithLifecycle()
    val height by viewModel.height.collectAsStateWithLifecycle()
    val steps by viewModel.steps.collectAsStateWithLifecycle()
    val cfg by viewModel.cfg.collectAsStateWithLifecycle()
    val sampler by viewModel.sampler.collectAsStateWithLifecycle()
    val seedText by viewModel.seedText.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val progressFraction by viewModel.progressFraction.collectAsStateWithLifecycle()
    val progressLabel by viewModel.progressLabel.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()
    val resultBitmap by viewModel.resultBitmap.collectAsStateWithLifecycle()
    val savedRef by viewModel.savedRef.collectAsStateWithLifecycle()
    val savedToChat by viewModel.savedToChat.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val sdState by viewModel.sdEngineState.collectAsStateWithLifecycle()
    val selectedModel by viewModel.selectedModel.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val shareImageTitle = stringResource(R.string.create_share_image_title)

    Scaffold(
        modifier = modifier,
        // Root Scaffold in EdgeMindNav already applies window insets once.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.mode_image)) }, windowInsets = WindowInsets(0, 0, 0, 0))
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---- Model status ----
            val loaded = sdState as? SdEngineState.Loaded
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Icon(Icons.Filled.Image, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = selectedModel?.name ?: stringResource(R.string.create_no_image_model_selected),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (loaded != null) {
                            Spacer(Modifier.size(8.dp))
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = stringResource(R.string.create_loaded_cd),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            loaded != null ->
                                stringResource(R.string.create_status_ready)
                            selectedModel != null ->
                                stringResource(R.string.create_status_downloaded)
                            else ->
                                stringResource(R.string.create_status_no_model)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    (sdState as? SdEngineState.Error)?.let { error ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = error.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (selectedModel == null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { onOpenModels(ModelsSection.IMAGE) }) { Text(stringResource(R.string.common_open_models)) }
                    }
                }
            }

            // ---- Prompt ----
            OutlinedTextField(
                value = prompt,
                onValueChange = viewModel::onPromptChange,
                label = { Text(stringResource(R.string.create_prompt_label)) },
                placeholder = { Text(stringResource(R.string.create_prompt_placeholder)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = negativePrompt,
                onValueChange = viewModel::onNegativePromptChange,
                label = { Text(stringResource(R.string.create_negative_prompt_label)) },
                placeholder = { Text(stringResource(R.string.create_negative_prompt_placeholder)) },
                modifier = Modifier.fillMaxWidth(),
            )

            // ---- Size presets ----
            Text(stringResource(R.string.create_size_label), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SIZE_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = width == preset.width && height == preset.height,
                        onClick = { viewModel.onSizeChange(preset.width, preset.height) },
                        label = { Text(preset.label) },
                    )
                }
            }

            // ---- Steps / CFG ----
            Text(
                text = stringResource(R.string.create_steps_label, steps),
                style = MaterialTheme.typography.titleSmall,
            )
            Slider(
                value = steps.toFloat(),
                onValueChange = { viewModel.onStepsChange(it.toInt()) },
                valueRange = SdGenerationRequest.MIN_STEPS.toFloat()..SdGenerationRequest.MAX_STEPS.toFloat(),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(
                    R.string.create_cfg_scale_label,
                    String.format(locale, "%.1f", cfg),
                ),
                style = MaterialTheme.typography.titleSmall,
            )
            Slider(
                value = cfg,
                onValueChange = viewModel::onCfgChange,
                valueRange = SdGenerationRequest.MIN_CFG..SdGenerationRequest.MAX_CFG,
                modifier = Modifier.fillMaxWidth(),
            )

            // ---- Sampler ----
            Text(stringResource(R.string.create_sampler_label), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SdSampler.entries.forEach { option ->
                    FilterChip(
                        selected = sampler == option,
                        onClick = { viewModel.onSamplerChange(option) },
                        label = { Text(stringResource(option.labelRes)) },
                    )
                }
            }

            // ---- Seed ----
            OutlinedTextField(
                value = seedText,
                onValueChange = viewModel::onSeedChange,
                label = { Text(stringResource(R.string.create_seed_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            errorMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            // ---- Generate / cancel + progress ----
            if (isGenerating) {
                LinearProgressIndicator(
                    progress = { progressFraction ?: 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(
                        text = progressLabel ?: stringResource(R.string.create_generating),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = viewModel::cancelGeneration) {
                        Icon(Icons.Filled.Stop, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.common_cancel))
                    }
                }
                Text(
                    text = stringResource(R.string.create_cpu_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Button(
                    onClick = viewModel::generate,
                    enabled = prompt.isNotBlank() && selectedModel != null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.create_generate_button))
                }
            }

            // ---- Result ----
            val bitmap = resultBitmap
            val image = result
            if (bitmap != null && image != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.create_generated_image_cd, image.request.prompt),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(image.width.toFloat() / image.height.toFloat()),
                )
                Text(
                    text = stringResource(
                        R.string.create_result_metadata,
                        image.width,
                        image.height,
                        pluralStringResource(R.plurals.create_steps, image.request.steps, image.request.steps),
                        stringResource(
                            R.string.create_cfg_value,
                            String.format(locale, "%.1f", image.request.cfgScale),
                        ),
                        image.seed,
                        stringResource(image.request.sampler.labelRes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.saveToChat(onSaveToChat) },
                        enabled = savedRef != null && !savedToChat && !isGenerating,
                    ) {
                        Text(if (savedToChat) stringResource(R.string.create_saved_to_chat) else stringResource(R.string.create_save_to_chat))
                    }
                    OutlinedButton(
                        onClick = {
                            val ref = savedRef ?: return@OutlinedButton
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                File(ref.path),
                            )
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "image/png"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(
                                Intent.createChooser(intent, shareImageTitle)
                            )
                        },
                        enabled = savedRef != null && !isGenerating,
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.common_share))
                    }
                }
                OutlinedButton(
                    onClick = viewModel::generate,
                    enabled = !isGenerating,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.create_regenerate_same_seed))
                }
            }
        }
    }
}
