package com.lwwzh.edgemind.ui.settings

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.data.ThemeMode
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        // Root Scaffold in EdgeMindNav already applies window insets once.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(title = { Text("Settings") }, windowInsets = WindowInsets(0, 0, 0, 0))
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "appearance") {
                SectionCard(title = "Appearance") {
                    Text("Theme", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                onClick = { viewModel.setThemeMode(mode) },
                                selected = settings.themeMode == mode,
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dynamic color", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    "Use colors from your wallpaper"
                                } else {
                                    "Requires Android 12 or newer"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.dynamicColor,
                            onCheckedChange = { viewModel.setDynamicColor(it) },
                            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                        )
                    }
                }
            }

            item(key = "system-prompt") {
                SectionCard(title = "System prompt") {
                    OutlinedTextField(
                        value = settings.systemPrompt,
                        onValueChange = { viewModel.setSystemPrompt(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("System prompt") },
                        minLines = 3,
                        maxLines = 6,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Sent at the start of every conversation when it is not empty.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "sampling") {
                SectionCard(title = "Sampling") {
                    SliderRow(
                        label = "Temperature",
                        valueText = String.format(Locale.US, "%.2f", settings.temperature),
                        value = settings.temperature,
                        valueRange = 0f..2f,
                        steps = 39,
                        onValueChange = { viewModel.setTemperature(it) },
                    )
                    SliderRow(
                        label = "Top P",
                        valueText = String.format(Locale.US, "%.2f", settings.topP),
                        value = settings.topP,
                        valueRange = 0f..1f,
                        steps = 19,
                        onValueChange = { viewModel.setTopP(it) },
                    )
                    SliderRow(
                        label = "Top K",
                        valueText = settings.topK.toString(),
                        value = settings.topK.toFloat(),
                        valueRange = 0f..100f,
                        steps = 99,
                        onValueChange = { viewModel.setTopK(it.toInt()) },
                    )
                    SliderRow(
                        label = "Repeat penalty",
                        valueText = String.format(Locale.US, "%.2f", settings.repeatPenalty),
                        value = settings.repeatPenalty,
                        valueRange = 0.5f..2f,
                        steps = 29,
                        onValueChange = { viewModel.setRepeatPenalty(it) },
                    )
                    SliderRow(
                        label = "Max tokens per reply",
                        valueText = settings.maxTokens.toString(),
                        value = settings.maxTokens.toFloat(),
                        valueRange = 128f..2048f,
                        steps = 15,
                        onValueChange = { viewModel.setMaxTokens(it.toInt()) },
                    )
                }
            }

            item(key = "performance") {
                SectionCard(title = "Performance") {
                    Text("Context size", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2048, 4096, 8192, 16384).forEach { size ->
                            FilterChip(
                                onClick = { viewModel.setContextSize(size) },
                                selected = settings.contextSize == size,
                                label = { Text(size.toString()) },
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Threads", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val options = listOf(0 to "Auto", 2 to "2", 4 to "4", 6 to "6", 8 to "8")
                        options.forEach { (value, label) ->
                            FilterChip(
                                onClick = { viewModel.setThreadCount(value) },
                                selected = settings.threadCount == value,
                                label = { Text(label) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Context size and thread count apply the next time a model is loaded " +
                            "(unload and load it again from the Models tab). Larger contexts use more RAM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "speech") {
                SectionCard(title = "Speech") {
                    Text("Read-aloud voice", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = settings.ttsVoice.orEmpty(),
                        onValueChange = { viewModel.setTtsVoice(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Voice ID (blank = model default)") },
                        singleLine = true,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Built-in voice of the loaded speech model — for example " +
                            "\"alba\" for PocketTTS. Speech models are downloaded and " +
                            "loaded from the Models tab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    SliderRow(
                        label = "Speaking speed",
                        valueText = String.format(Locale.US, "%.2f×", settings.ttsSpeed),
                        value = settings.ttsSpeed,
                        valueRange = 0.5f..2f,
                        steps = 29,
                        onValueChange = { viewModel.setTtsSpeed(it) },
                    )
                    Text(
                        text = "Speed applies where the loaded model supports it; " +
                            "some models use a fixed speaking rate.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "about") {
                SectionCard(title = "About this workstation") {
                    // Brand lockup (logo + name): reversed on dark, standard on light.
                    val darkTheme = when (settings.themeMode) {
                        ThemeMode.DARK -> true
                        ThemeMode.LIGHT -> false
                        ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    }
                    Image(
                        painter = painterResource(
                            if (darkTheme) R.drawable.brand_reversed else R.drawable.brand_standard
                        ),
                        contentDescription = "EdgeMind brand",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Text generation runs locally via llama.cpp (ggml, CPU, arm64). " +
                            "Speech runs locally via audio.cpp as a separate native engine: " +
                            "attach audio and transcribe it, or tap the speaker on a reply to hear it " +
                            "read aloud. Image generation (stable-diffusion.cpp) remains planned.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                valueText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
    }
}
