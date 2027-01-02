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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.data.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]

    Scaffold(
        modifier = modifier,
        // Root Scaffold in EdgeMindNav already applies window insets once.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_settings)) },
                windowInsets = WindowInsets(0, 0, 0, 0),
                navigationIcon = {
                    if (onClose != null) {
                        IconButton(onClick = onClose) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.common_close),
                            )
                        }
                    }
                },
            )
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
                SectionCard(title = stringResource(R.string.settings_appearance)) {
                    Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                onClick = { viewModel.setThemeMode(mode) },
                                selected = settings.themeMode == mode,
                                label = {
                                    Text(
                                        stringResource(
                                            when (mode) {
                                                ThemeMode.SYSTEM -> R.string.settings_theme_system
                                                ThemeMode.LIGHT -> R.string.settings_theme_light
                                                ThemeMode.DARK -> R.string.settings_theme_dark
                                            },
                                        ),
                                    )
                                },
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
                            Text(stringResource(R.string.settings_dynamic_color), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    stringResource(R.string.settings_dynamic_color_wallpaper)
                                } else {
                                    stringResource(R.string.settings_requires_android_12)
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

            item(key = "language") {
                SectionCard(title = stringResource(R.string.settings_language)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val currentLanguage = viewModel.languageOverride
                        AppLanguage.entries.forEach { language ->
                            FilterChip(
                                onClick = { viewModel.setLanguageOverride(language) },
                                selected = currentLanguage == language,
                                label = {
                                    Text(
                                        stringResource(
                                            when (language) {
                                                AppLanguage.SYSTEM -> R.string.settings_theme_system
                                                AppLanguage.ENGLISH -> R.string.settings_language_english
                                                AppLanguage.SIMPLIFIED_CHINESE -> R.string.settings_language_chinese
                                            },
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }
            }

            item(key = "system-prompt") {
                SectionCard(title = stringResource(R.string.settings_system_prompt)) {
                    OutlinedTextField(
                        value = settings.systemPrompt,
                        onValueChange = { viewModel.setSystemPrompt(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.settings_system_prompt)) },
                        minLines = 3,
                        maxLines = 6,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_system_prompt_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "sampling") {
                SectionCard(title = stringResource(R.string.settings_sampling)) {
                    SliderRow(
                        label = stringResource(R.string.settings_temperature),
                        valueText = String.format(locale, "%.2f", settings.temperature),
                        value = settings.temperature,
                        valueRange = 0f..2f,
                        steps = 39,
                        onValueChange = { viewModel.setTemperature(it) },
                    )
                    SliderRow(
                        label = stringResource(R.string.settings_top_p),
                        valueText = String.format(locale, "%.2f", settings.topP),
                        value = settings.topP,
                        valueRange = 0f..1f,
                        steps = 19,
                        onValueChange = { viewModel.setTopP(it) },
                    )
                    SliderRow(
                        label = stringResource(R.string.settings_top_k),
                        valueText = settings.topK.toString(),
                        value = settings.topK.toFloat(),
                        valueRange = 0f..100f,
                        steps = 99,
                        onValueChange = { viewModel.setTopK(it.toInt()) },
                    )
                    SliderRow(
                        label = stringResource(R.string.settings_repeat_penalty),
                        valueText = String.format(locale, "%.2f", settings.repeatPenalty),
                        value = settings.repeatPenalty,
                        valueRange = 0.5f..2f,
                        steps = 29,
                        onValueChange = { viewModel.setRepeatPenalty(it) },
                    )
                    SliderRow(
                        label = stringResource(R.string.settings_max_tokens),
                        valueText = settings.maxTokens.toString(),
                        value = settings.maxTokens.toFloat(),
                        valueRange = 128f..2048f,
                        steps = 15,
                        onValueChange = { viewModel.setMaxTokens(it.toInt()) },
                    )
                }
            }

            item(key = "performance") {
                SectionCard(title = stringResource(R.string.settings_performance)) {
                    Text(stringResource(R.string.settings_context_size), style = MaterialTheme.typography.labelLarge)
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
                    Text(stringResource(R.string.settings_threads), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val options = listOf(0 to stringResource(R.string.settings_threads_auto), 2 to "2", 4 to "4", 6 to "6", 8 to "8")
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
                        text = stringResource(R.string.settings_performance_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "speech") {
                SectionCard(title = stringResource(R.string.settings_speech)) {
                    Text(stringResource(R.string.settings_read_aloud_voice), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = settings.ttsVoice.orEmpty(),
                        onValueChange = { viewModel.setTtsVoice(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.settings_voice_id_label)) },
                        singleLine = true,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_voice_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    SliderRow(
                        label = stringResource(R.string.settings_speaking_speed),
                        valueText = String.format(locale, "%.2f×", settings.ttsSpeed),
                        value = settings.ttsSpeed,
                        valueRange = 0.5f..2f,
                        steps = 29,
                        onValueChange = { viewModel.setTtsSpeed(it) },
                    )
                    Text(
                        text = stringResource(R.string.settings_speaking_speed_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "about") {
                SectionCard(title = stringResource(R.string.settings_about_title)) {
                    // Brand lockup (logo + name, tight transparent crop): reversed on dark, standard on
                    // light. Fit (never Crop) so wide screens/landscape shrink it instead of cropping it.
                    val darkTheme = when (settings.themeMode) {
                        ThemeMode.DARK -> true
                        ThemeMode.LIGHT -> false
                        ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    }
                    Image(
                        painter = painterResource(
                            if (darkTheme) R.drawable.brand_reversed else R.drawable.brand_standard
                        ),
                        contentDescription = stringResource(R.string.settings_edgemind_brand_cd),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.settings_about_body),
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
