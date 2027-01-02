package com.yanwenzi.peixue

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yanwenzi.peixue.domain.model.AppearanceSettings
import com.yanwenzi.peixue.service.PeixueGraph
import com.yanwenzi.peixue.ui.navigation.PeixueApp
import com.yanwenzi.peixue.ui.theme.PeixueTheme
import com.yanwenzi.peixue.ui.theme.resolveDarkTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val graph = remember { PeixueGraph.get(applicationContext) }
            // 首帧设置尚未读出时先用默认外观，读出后随 DataStore 流自动刷新；
            // 在设置页改动外观会立刻触发重组，整个界面即时换色。
            val settings by graph.repositories.settings.observeSettings()
                .collectAsStateWithLifecycle(initialValue = null)
            val appearance = settings?.appearance ?: AppearanceSettings()
            PeixueTheme(
                darkTheme = resolveDarkTheme(appearance.themeMode, isSystemInDarkTheme()),
                dynamicColor = appearance.dynamicColor,
                themeId = appearance.themeId,
            ) {
                PeixueApp(graph.repositories)
            }
        }
    }
}
