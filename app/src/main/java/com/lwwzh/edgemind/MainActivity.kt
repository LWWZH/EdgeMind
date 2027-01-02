package com.lwwzh.edgemind

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lwwzh.edgemind.core.data.AppSettings
import com.lwwzh.edgemind.core.refreshLocalizedContext
import com.lwwzh.edgemind.ui.EdgeMindNav
import com.lwwzh.edgemind.ui.theme.EdgeMindTheme

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Snapshot the per-app locales for non-Compose string lookups (see LocalizedContext).
        refreshLocalizedContext()
        enableEdgeToEdge()

        val container = (application as EdgeMindApplication).container

        setContent {
            val settings by container.settingsRepository.settings
                .collectAsStateWithLifecycle(initialValue = AppSettings())
            EdgeMindTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    EdgeMindNav(container = container)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Also refresh on return to foreground (e.g. after a system-settings locale change).
        refreshLocalizedContext()
    }
}
