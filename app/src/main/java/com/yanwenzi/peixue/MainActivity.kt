package com.yanwenzi.peixue

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.yanwenzi.peixue.data.fake.FakeAppContainer
import com.yanwenzi.peixue.ui.navigation.PeixueApp
import com.yanwenzi.peixue.ui.theme.PeixueTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PeixueTheme {
                val container = remember { FakeAppContainer() }
                PeixueApp(container.repositories)
            }
        }
    }
}
