package com.yanwenzi.peixue.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yanwenzi.peixue.ui.components.*
import com.yanwenzi.peixue.ui.state.ContactsUiState

@Composable
fun ContactsScreen(
    state: ContactsUiState,
    onActivate: (String) -> Unit = {},
    onOpenPersona: (String) -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        MainScreenHeader("联系人", "同一套记忆，不同的相处方式")
        ScreenStatus(state)
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.personas, key = { it.id }) { persona ->
                val active = persona.id == state.activePersonaId
                Card(modifier = Modifier.fillMaxWidth().clickable { onOpenPersona(persona.id) }) {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PersonaAvatar(persona)
                        Column(Modifier.weight(1f)) {
                            Text("${persona.name}${if (active) " · 当前" else ""}", style = MaterialTheme.typography.titleMedium)
                            Text(persona.tagline, style = MaterialTheme.typography.bodyMedium)
                            Text(if (persona.relationshipEnabled) "感情发展已开启" else "感情发展默认关闭", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onActivate(persona.id) }, enabled = !active) { Text(if (active) "使用中" else "切换") }
                    }
                }
            }
            item {
                OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("自定义人格（问卷 / 试演 / 对照）") }
            }
        }
    }
}
