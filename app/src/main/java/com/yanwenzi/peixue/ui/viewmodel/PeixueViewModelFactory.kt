package com.yanwenzi.peixue.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.domain.repository.AppRepositories
import com.yanwenzi.peixue.ui.system.PermissionInspector
import com.yanwenzi.peixue.ui.system.ProviderStore

/**
 * 手写工厂：App 只依赖 Repository 接口，真实实现接入后这里换掉注入入口即可。
 * [personaId] 供角色页使用，[draftPersonaId] / [draftPersona] 供自定义人格编辑使用。
 */
class PeixueViewModelFactory(
    private val repositories: AppRepositories,
    private val permissionInspector: PermissionInspector? = null,
    private val providerStore: ProviderStore? = null,
    private val personaId: String? = null,
    private val draftPersonaId: String? = null,
    private val draftPersona: Persona? = null,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = when {
        modelClass.isAssignableFrom(ChatViewModel::class.java) -> ChatViewModel(repositories)
        modelClass.isAssignableFrom(MessageViewModel::class.java) -> MessageViewModel(repositories)
        modelClass.isAssignableFrom(ConversationListViewModel::class.java) ->
            ConversationListViewModel(repositories)
        modelClass.isAssignableFrom(ContactsViewModel::class.java) -> ContactsViewModel(repositories)
        modelClass.isAssignableFrom(PersonaDetailViewModel::class.java) ->
            PersonaDetailViewModel(repositories, requireNotNull(personaId) { "personaId is required" })
        modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
            SettingsViewModel(repositories, permissionInspector)
        modelClass.isAssignableFrom(ModelSettingsViewModel::class.java) ->
            ModelSettingsViewModel(repositories, providerStore)
        modelClass.isAssignableFrom(OnboardingViewModel::class.java) ->
            OnboardingViewModel(repositories, permissionInspector, providerStore)
        modelClass.isAssignableFrom(CustomPersonaViewModel::class.java) ->
            CustomPersonaViewModel(repositories, draftPersonaId, draftPersona)
        else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    } as T
}
